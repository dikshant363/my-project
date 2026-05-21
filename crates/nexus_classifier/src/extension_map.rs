use nexus_proto::FileCategory;
use once_cell::sync::Lazy;
use std::collections::HashMap;

/// A static mapping from lowercase file extension to
/// `(FileCategory, subcategory, suggested_folder, base_confidence)`.
pub type ExtInfo = (FileCategory, &'static str, &'static str, f32);

pub static EXTENSION_MAP: Lazy<HashMap<&'static str, ExtInfo>> = Lazy::new(|| {
    let mut m: HashMap<&'static str, ExtInfo> = HashMap::new();

    // ── Images ────────────────────────────────────────────────────────────────
    for ext in &[
        "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "tiff", "tif", "svg", "raw",
        "cr2", "cr3", "nef", "arw", "dng",
    ] {
        m.insert(ext, (FileCategory::Images, "Photo", "Images/Photos", 90.0));
    }

    // ── Videos ────────────────────────────────────────────────────────────────
    for ext in &[
        "mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "m4v", "3gp", "ts", "mts",
    ] {
        m.insert(ext, (FileCategory::Videos, "Video", "Videos", 90.0));
    }

    // ── Audio ─────────────────────────────────────────────────────────────────
    for ext in &[
        "mp3", "flac", "aac", "wav", "ogg", "m4a", "wma", "opus", "aiff",
    ] {
        m.insert(ext, (FileCategory::Audio, "Music", "Music", 90.0));
    }

    // ── Documents ─────────────────────────────────────────────────────────────
    for ext in &[
        "pdf", "doc", "docx", "odt", "txt", "rtf", "md", "pages", "tex", "epub", "mobi",
    ] {
        m.insert(
            ext,
            (FileCategory::Documents, "Document", "Documents", 90.0),
        );
    }

    // ── Spreadsheets ──────────────────────────────────────────────────────────
    for ext in &["xls", "xlsx", "csv", "ods", "numbers"] {
        m.insert(
            ext,
            (
                FileCategory::Spreadsheets,
                "Spreadsheet",
                "Documents/Spreadsheets",
                90.0,
            ),
        );
    }

    // ── Presentations ─────────────────────────────────────────────────────────
    for ext in &["ppt", "pptx", "odp", "key"] {
        m.insert(
            ext,
            (
                FileCategory::Presentations,
                "Presentation",
                "Documents/Presentations",
                90.0,
            ),
        );
    }

    // ── Archives ──────────────────────────────────────────────────────────────
    for ext in &[
        "zip", "tar", "gz", "rar", "7z", "bz2", "xz", "zst", "tgz", "tbz2",
    ] {
        m.insert(ext, (FileCategory::Archives, "Archive", "Archives", 90.0));
    }

    // ── Code ──────────────────────────────────────────────────────────────────
    for ext in &[
        "rs",
        "py",
        "js",
        "ts",
        "kt",
        "swift",
        "java",
        "go",
        "c",
        "cpp",
        "h",
        "hpp",
        "sh",
        "bash",
        "zsh",
        "yaml",
        "yml",
        "toml",
        "json",
        "xml",
        "html",
        "css",
        "scss",
        "sql",
        "dockerfile",
    ] {
        m.insert(ext, (FileCategory::Code, "Source", "Code", 85.0));
    }

    // ── Executables ───────────────────────────────────────────────────────────
    for ext in &["apk", "exe", "dmg", "deb", "rpm", "appimage", "msi", "ipa"] {
        m.insert(
            ext,
            (FileCategory::Executables, "App", "Downloads/Apps", 85.0),
        );
    }

    m
});
