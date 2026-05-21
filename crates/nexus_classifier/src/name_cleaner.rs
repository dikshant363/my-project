/// Clean a raw filename stem into a human-readable display name.
///
/// Rules (applied in order):
/// 1. Strip leading/trailing whitespace and underscores.
/// 2. Strip trailing version/copy/final suffixes (case-insensitive).
/// 3. Replace remaining `_` and `-` with spaces.
/// 4. Insert a space before every uppercase letter that follows a lowercase letter (camelCase split).
/// 5. Collapse consecutive whitespace.
/// 6. Capitalize the first letter.
pub fn clean_name(stem: &str) -> String {
    if stem.is_empty() {
        return String::new();
    }

    // 1. Strip leading/trailing whitespace and underscores.
    let s = stem.trim().trim_matches('_').trim();

    if s.is_empty() {
        return String::new();
    }

    // 2. Strip trailing version/copy/final suffixes (case-insensitive, repeated).
    let s = strip_suffixes(s);

    // 3. Replace `_` and `-` with spaces.
    let s: String = s
        .chars()
        .map(|c| if c == '_' || c == '-' { ' ' } else { c })
        .collect();

    // 4. Split camelCase: insert space before uppercase letter following a lowercase letter.
    let mut with_spaces = String::with_capacity(s.len() + 8);
    let chars: Vec<char> = s.chars().collect();
    for (i, &ch) in chars.iter().enumerate() {
        if i > 0 && ch.is_uppercase() && chars[i - 1].is_lowercase() {
            with_spaces.push(' ');
        }
        with_spaces.push(ch);
    }

    // 5. Collapse multiple spaces.
    let collapsed = collapse_spaces(&with_spaces);

    // 6. Capitalize first letter.
    capitalize_first(&collapsed)
}

/// Strips known trailing suffixes repeatedly until no more can be removed.
/// Suffixes handled: `_v<digits>`, `_final`, `_copy`, ` - copy`, ` - final`,
/// `(1)`, `(2)`, ... `(9)`, trailing spaces/underscores.
fn strip_suffixes(s: &str) -> String {
    let mut current = s.to_string();
    loop {
        let trimmed = current.trim().trim_matches('_').trim().to_string();
        let lower = trimmed.to_lowercase();

        // Try each suffix pattern.
        let stripped = try_strip_suffix(&trimmed, &lower);
        if stripped == trimmed {
            // No more stripping possible.
            return trimmed;
        }
        current = stripped;
    }
}

fn try_strip_suffix(s: &str, lower: &str) -> String {
    // Trailing `(n)` where n is a digit.
    if lower.ends_with(')') {
        if let Some(open) = lower.rfind('(') {
            let inner = &lower[open + 1..lower.len() - 1];
            if inner.chars().all(|c| c.is_ascii_digit()) {
                return s[..open].trim_end_matches('_').trim().to_string();
            }
        }
    }

    // Trailing ` - copy` or ` - final` (case-insensitive).
    for suffix in &[" - copy", " - final", "- copy", "- final"] {
        if lower.ends_with(suffix) {
            return s[..s.len() - suffix.len()]
                .trim_end_matches('_')
                .trim()
                .to_string();
        }
    }

    // Trailing `_final`, `_copy` (case-insensitive).
    for suffix in &["_final", "_copy"] {
        if lower.ends_with(suffix) {
            return s[..s.len() - suffix.len()]
                .trim_end_matches('_')
                .trim()
                .to_string();
        }
    }

    // Trailing `_v<digits>` (e.g., `_v2`, `_v12`).
    if let Some(idx) = find_version_suffix_start(lower) {
        return s[..idx].trim_end_matches('_').trim().to_string();
    }

    s.to_string()
}

/// Returns the start index of a trailing `_v<digits>` suffix, or `None`.
fn find_version_suffix_start(s: &str) -> Option<usize> {
    // Walk backwards: must end in digits, preceded by 'v', preceded by '_'.
    let bytes = s.as_bytes();
    let len = bytes.len();
    if len < 3 {
        return None;
    }
    let mut i = len;
    // Consume trailing digits.
    while i > 0 && bytes[i - 1].is_ascii_digit() {
        i -= 1;
    }
    if i == len {
        return None; // No trailing digits.
    }
    if i > 0 && bytes[i - 1] == b'v' {
        i -= 1;
    } else {
        return None;
    }
    if i > 0 && bytes[i - 1] == b'_' {
        return Some(i - 1);
    }
    None
}

fn collapse_spaces(s: &str) -> String {
    let mut result = String::with_capacity(s.len());
    let mut prev_space = false;
    for ch in s.chars() {
        if ch == ' ' {
            if !prev_space {
                result.push(' ');
            }
            prev_space = true;
        } else {
            result.push(ch);
            prev_space = false;
        }
    }
    result.trim().to_string()
}

fn capitalize_first(s: &str) -> String {
    let mut chars = s.chars();
    match chars.next() {
        None => String::new(),
        Some(first) => {
            let upper: String = first.to_uppercase().collect();
            upper + chars.as_str()
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn clean_screenshot_with_date_and_final() {
        assert_eq!(
            clean_name("screenshot_20230401_final"),
            "Screenshot 20230401"
        );
    }

    #[test]
    fn clean_my_invoice_v2() {
        assert_eq!(clean_name("MyInvoice_v2"), "My Invoice");
    }

    #[test]
    fn clean_empty_string_no_panic() {
        let result = clean_name("");
        assert!(result.is_empty() || result == "File");
    }

    #[test]
    fn clean_whitespace_only_no_panic() {
        let result = clean_name("   ");
        assert!(result.is_empty() || result == "File");
    }

    #[test]
    fn clean_underscore_only_no_panic() {
        let result = clean_name("___");
        assert!(result.is_empty() || result == "File");
    }

    #[test]
    fn clean_simple_lower() {
        // clean_name only capitalizes the first letter of the whole string,
        // not each word — "hello_world" becomes "Hello world" after underscore→space.
        assert_eq!(clean_name("hello_world"), "Hello world");
    }

    #[test]
    fn clean_copy_suffix() {
        assert_eq!(clean_name("document - Copy"), "Document");
    }

    #[test]
    fn clean_parenthetical_number() {
        assert_eq!(clean_name("photo(2)"), "Photo");
    }
}
