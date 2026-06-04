mod extension_map;
mod folder_patterns;
pub mod name_cleaner;

use extension_map::EXTENSION_MAP;
use folder_patterns::{FolderPattern, PatternAction, FOLDER_PATTERNS};
use name_cleaner::clean_name;
use nexus_proto::{Classification, FileCategory, FileClassifier, ScannedFile};

/// Rule-based file classifier. No network calls, no disk I/O.
pub struct RuleClassifier;

impl RuleClassifier {
    pub fn new() -> Self {
        Self
    }
}

impl Default for RuleClassifier {
    fn default() -> Self {
        Self::new()
    }
}

impl FileClassifier for RuleClassifier {
    fn classify(&self, file: &ScannedFile) -> Classification {
        // 1. Normalize extension to lowercase (already stored lowercased by scanner,
        //    but defensive normalization here for callers that build ScannedFile manually).
        let ext = file.extension.as_deref().map(|e| e.to_lowercase());

        // 2. Look up extension in the map.
        let (mut category, mut subcategory, mut suggested_folder, mut confidence) =
            if let Some(ext_str) = ext.as_deref() {
                if let Some(&(ref cat, sub, folder, conf)) = EXTENSION_MAP.get(ext_str) {
                    (cat.clone(), Some(sub.to_string()), folder.to_string(), conf)
                } else {
                    (FileCategory::Other, None, "Other".to_string(), 50.0)
                }
            } else {
                (FileCategory::Other, None, "Other".to_string(), 40.0)
            };

        // 3. Run folder/name patterns.
        let path_str = file.path.to_string_lossy().to_lowercase();
        let name_lower = file.name.to_lowercase();
        // Strip extension from name to get stem for some pattern checks.
        let name_stem_lower: &str = if let Some(ext_str) = ext.as_deref() {
            // Remove extension suffix from lowercased name.
            let suffix = format!(".{}", ext_str);
            if name_lower.ends_with(&suffix) {
                &name_lower[..name_lower.len() - suffix.len()]
            } else {
                &name_lower
            }
        } else {
            &name_lower
        };

        let mut reason_parts: Vec<&str> = Vec::new();

        for pattern in FOLDER_PATTERNS {
            // Guard check: skip if the current category doesn't satisfy the guard.
            if !pattern.guard.allows(&category) {
                continue;
            }

            // We match against path for PathContains, name for Name*.
            // For name-based patterns we use the full lowercased name (including extension)
            // because keywords like "invoice" are typically in the stem.
            let matched = match_pattern(pattern, &path_str, name_stem_lower);
            if !matched {
                continue;
            }

            match &pattern.action {
                PatternAction::Override {
                    category: cat,
                    subcategory: sub,
                    folder,
                    confidence: conf,
                } => {
                    category = cat.clone();
                    subcategory = sub.map(|s| s.to_string());
                    suggested_folder = folder.to_string();
                    confidence = *conf;
                    reason_parts.push(pattern.pattern);
                }
                PatternAction::SetCategory {
                    category: cat,
                    subcategory: sub,
                    folder,
                    confidence_override,
                    boost,
                } => {
                    category = cat.clone();
                    if let Some(s) = sub {
                        subcategory = Some(s.to_string());
                    }
                    if let Some(f) = folder {
                        suggested_folder = f.to_string();
                    }
                    if let Some(co) = confidence_override {
                        confidence = *co;
                    } else {
                        confidence = (confidence + boost).min(99.0);
                    }
                    reason_parts.push(pattern.pattern);
                }
                PatternAction::Boost { boost } => {
                    confidence = (confidence + boost).min(99.0);
                    reason_parts.push(pattern.pattern);
                }
                PatternAction::Annotate { note } => {
                    reason_parts.push(note);
                }
            }
        }

        // 5. Compute suggested_name from the filename stem + original extension.
        //    The extension MUST be preserved so that the file remains openable after being moved.
        //    Only the stem is cleaned (camelCase split, version suffix strip, smart capitalize).
        let stem = file
            .path
            .file_stem()
            .map(|s| s.to_string_lossy().into_owned())
            .unwrap_or_default();
        let clean_stem = clean_name(&stem);
        let suggested_name = match file.extension.as_deref() {
            Some(ext) if !ext.is_empty() => format!("{}.{}", clean_stem, ext),
            _ => clean_stem,
        };

        // 6. Build reason string.
        let reason = if reason_parts.is_empty() {
            format!("extension: {}", ext.as_deref().unwrap_or("none"))
        } else {
            format!("matched: {}", reason_parts.join(", "))
        };

        Classification {
            category,
            subcategory,
            suggested_folder,
            suggested_name,
            confidence,
            reason,
        }
    }
}

/// Evaluate a single pattern against the (lowercased) path string and name stem.
fn match_pattern(pattern: &FolderPattern, lower_path: &str, lower_name_stem: &str) -> bool {
    use folder_patterns::MatchOn;
    match pattern.match_on {
        MatchOn::PathContains => lower_path.contains(pattern.pattern),
        MatchOn::NameContains => lower_name_stem.contains(pattern.pattern),
        MatchOn::NameStartsWith => lower_name_stem.starts_with(pattern.pattern),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use nexus_proto::ScannedFile;
    use std::path::PathBuf;

    fn make_file(path: &str) -> ScannedFile {
        let p = PathBuf::from(path);
        let name = p
            .file_name()
            .map(|n| n.to_string_lossy().into_owned())
            .unwrap_or_default();
        let extension = p.extension().map(|e| e.to_string_lossy().to_lowercase());
        ScannedFile {
            path: p,
            name,
            extension,
            size_bytes: 1024,
            modified_ms: 0,
        }
    }

    fn category_name(cat: &FileCategory) -> &'static str {
        match cat {
            FileCategory::Images => "Images",
            FileCategory::Videos => "Videos",
            FileCategory::Audio => "Audio",
            FileCategory::Documents => "Documents",
            FileCategory::Spreadsheets => "Spreadsheets",
            FileCategory::Presentations => "Presentations",
            FileCategory::Archives => "Archives",
            FileCategory::Code => "Code",
            FileCategory::Executables => "Executables",
            FileCategory::Screenshots => "Screenshots",
            FileCategory::Finance => "Finance",
            FileCategory::Career => "Career",
            FileCategory::Legal => "Legal",
            FileCategory::Downloads => "Downloads",
            FileCategory::Other => "Other",
        }
    }

    #[test]
    fn golden_classify_fixture() {
        let fixture_path = concat!(
            env!("CARGO_MANIFEST_DIR"),
            "/../../tooling/fixtures/golden_classify.json"
        );
        let content = std::fs::read_to_string(fixture_path).expect("golden fixture should exist");
        let cases: Vec<serde_json::Value> =
            serde_json::from_str(&content).expect("fixture should be valid JSON");

        let classifier = RuleClassifier::new();
        let mut failures: Vec<String> = Vec::new();

        for case in &cases {
            let path = case["path"].as_str().expect("path field required");
            let expected = case["expected_category"]
                .as_str()
                .expect("expected_category required");
            let file = make_file(path);
            let classification = classifier.classify(&file);
            let actual = category_name(&classification.category);
            if actual != expected {
                failures.push(format!(
                    "FAIL: {} → got {:?}, expected {}",
                    path, actual, expected
                ));
            }
        }

        assert!(
            failures.is_empty(),
            "Golden test failures:\n{}",
            failures.join("\n")
        );
    }

    #[test]
    fn name_cleaner_screenshot_date_final() {
        assert_eq!(
            name_cleaner::clean_name("screenshot_20230401_final"),
            "Screenshot 20230401"
        );
    }

    #[test]
    fn name_cleaner_my_invoice_v2() {
        assert_eq!(name_cleaner::clean_name("MyInvoice_v2"), "My Invoice");
    }

    #[test]
    fn name_cleaner_empty_no_panic() {
        let result = name_cleaner::clean_name("");
        assert!(result.is_empty() || result == "File");
    }

    #[test]
    fn unknown_extension_is_other_or_downloads() {
        let classifier = RuleClassifier::new();
        let file = make_file("/sdcard/some_folder/weird_file.xyz123");
        let c = classifier.classify(&file);
        assert!(
            matches!(c.category, FileCategory::Other | FileCategory::Downloads),
            "unexpected category: {:?}",
            c.category
        );
        assert!(
            c.confidence <= 55.0,
            "unknown extension confidence should be ≤ 55, got {}",
            c.confidence
        );
    }

    #[test]
    fn downloads_path_unknown_ext_becomes_downloads() {
        let classifier = RuleClassifier::new();
        let file = make_file("/sdcard/Downloads/somefile.xyz");
        let c = classifier.classify(&file);
        assert!(
            matches!(c.category, FileCategory::Downloads),
            "file in Downloads path should be Downloads, got {:?}",
            c.category
        );
    }
}
