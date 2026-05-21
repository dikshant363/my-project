// Allow clippy lints that fire in the UniFFI-generated scaffolding included below.
// The generated code (nexus.uniffi.rs) is not under our control.
#![allow(clippy::empty_line_after_doc_comments)]

// UniFFI dictionary structs must be defined BEFORE include_scaffolding!
// because the generated scaffolding's `#[::uniffi::udl_derive(Record)]`
// consumes the struct declaration and emits only the FFI impl.

#[derive(Debug, Clone)]
pub struct ClassifiedFile {
    pub path: String,
    pub name: String,
    pub extension: Option<String>,
    pub size_bytes: u64,
    pub modified_ms: i64,
    pub category: String,
    pub subcategory: Option<String>,
    pub suggested_folder: String,
    pub suggested_name: String,
    pub confidence: f32,
    pub reason: String,
}

#[derive(Debug, Clone)]
pub struct DuplicateGroup {
    pub file_paths: Vec<String>,
    pub duplicate_type: String,
    pub confidence: f32,
}

#[derive(Debug, Clone)]
pub struct HistoryEntry {
    pub action_id: String,
    pub action_type: String,
    pub src_path: String,
    pub dst_path: Option<String>,
    pub timestamp_ms: i64,
    pub undone: bool,
}

#[derive(Debug, Clone)]
pub struct OrganizeSuggestion {
    pub file_path: String,
    pub file_name: String,
    pub suggested_folder: String,
    pub suggested_name: String,
    pub category: String,
    pub subcategory: Option<String>,
    pub confidence: f32,
    pub reason: String,
}

uniffi::include_scaffolding!("nexus");

use nexus_classifier::RuleClassifier;
use nexus_dedup as dedup;
use nexus_history::{ActionType, HistoryDb, HistoryEntry as HistEntry};
use nexus_proto::{FileClassifier, FileScanner, NexusError, ProgressSink, ScannedFile};
use nexus_scanner::WalkDirScanner;
use std::path::Path;

// ─── Internal helpers ─────────────────────────────────────────────────────────

struct NoopProgress;

impl ProgressSink for NoopProgress {
    fn on_progress(&self, _scanned: usize, _total: usize) {}
}

fn classify_files(root: &str) -> Result<Vec<nexus_proto::ClassifiedFile>, NexusError> {
    let scanner = WalkDirScanner;
    let classifier = RuleClassifier::new();
    let files = scanner.scan(Path::new(root), &NoopProgress)?;
    Ok(files
        .into_iter()
        .map(|f| {
            let c = classifier.classify(&f);
            nexus_proto::ClassifiedFile {
                file: f,
                classification: c,
            }
        })
        .collect())
}

fn proto_to_ffi(cf: nexus_proto::ClassifiedFile) -> ClassifiedFile {
    ClassifiedFile {
        path: cf.file.path.to_string_lossy().into_owned(),
        name: cf.file.name,
        extension: cf.file.extension,
        size_bytes: cf.file.size_bytes,
        modified_ms: cf.file.modified_ms,
        category: format!("{:?}", cf.classification.category),
        subcategory: cf.classification.subcategory,
        suggested_folder: cf.classification.suggested_folder,
        suggested_name: cf.classification.suggested_name,
        confidence: cf.classification.confidence,
        reason: cf.classification.reason,
    }
}

fn ffi_to_scanned(cf: &ClassifiedFile) -> ScannedFile {
    ScannedFile {
        path: std::path::PathBuf::from(&cf.path),
        name: cf.name.clone(),
        extension: cf.extension.clone(),
        size_bytes: cf.size_bytes,
        modified_ms: cf.modified_ms,
    }
}

fn open_db(db_path: &str) -> Result<HistoryDb, NexusError> {
    HistoryDb::open(Path::new(db_path))
}

fn now_ms() -> i64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

// ─── Public API ───────────────────────────────────────────────────────────────

pub fn scan_and_classify(root: String) -> Result<Vec<ClassifiedFile>, NexusError> {
    Ok(classify_files(&root)?
        .into_iter()
        .map(proto_to_ffi)
        .collect())
}

pub fn core_version() -> String {
    env!("CARGO_PKG_VERSION").to_owned()
}

// ── File operations ──────────────────────────────────────────────────────────

pub fn move_file(
    src_path: String,
    dst_path: String,
    db_path: String,
) -> Result<String, NexusError> {
    if let Some(parent) = Path::new(&dst_path).parent() {
        std::fs::create_dir_all(parent).map_err(NexusError::Io)?;
    }
    std::fs::rename(&src_path, &dst_path).map_err(NexusError::Io)?;
    let db = open_db(&db_path)?;
    let entry = HistEntry {
        action_id: String::new(),
        action_type: ActionType::Move,
        src_path,
        dst_path: Some(dst_path),
        timestamp_ms: now_ms(),
        undone: false,
    };
    db.record(entry)
}

pub fn rename_file(path: String, new_name: String, db_path: String) -> Result<String, NexusError> {
    let src = Path::new(&path);
    let dst = src
        .parent()
        .ok_or_else(|| NexusError::ScanFailed("path has no parent".to_string()))?
        .join(&new_name);
    let dst_str = dst.to_string_lossy().into_owned();
    std::fs::rename(&path, &dst).map_err(NexusError::Io)?;
    let db = open_db(&db_path)?;
    let entry = HistEntry {
        action_id: String::new(),
        action_type: ActionType::Rename,
        src_path: path,
        dst_path: Some(dst_str),
        timestamp_ms: now_ms(),
        undone: false,
    };
    db.record(entry)
}

pub fn trash_file(path: String, trash_dir: String, db_path: String) -> Result<String, NexusError> {
    std::fs::create_dir_all(&trash_dir).map_err(NexusError::Io)?;
    let filename = Path::new(&path)
        .file_name()
        .map(|n| n.to_string_lossy().into_owned())
        .unwrap_or_else(|| "unknown".to_string());
    // Use a UUID prefix in the trash filename to avoid collisions.
    let collision_id = uuid::Uuid::new_v4().to_string();
    let trash_path = format!("{}/{}__{}", trash_dir, collision_id, filename);
    std::fs::rename(&path, &trash_path).map_err(NexusError::Io)?;
    let db = open_db(&db_path)?;
    let entry = HistEntry {
        action_id: String::new(),
        action_type: ActionType::Trash,
        src_path: path,
        dst_path: Some(trash_path),
        timestamp_ms: now_ms(),
        undone: false,
    };
    db.record(entry)
}

pub fn mkdir_p(path: String, db_path: String) -> Result<String, NexusError> {
    std::fs::create_dir_all(&path).map_err(NexusError::Io)?;
    let db = open_db(&db_path)?;
    let entry = HistEntry {
        action_id: String::new(),
        action_type: ActionType::Mkdir,
        src_path: path,
        dst_path: None,
        timestamp_ms: now_ms(),
        undone: false,
    };
    db.record(entry)
}

pub fn undo_action(action_id: String, db_path: String) -> Result<(), NexusError> {
    let db = open_db(&db_path)?;
    let entry = db.undo(&action_id)?;
    match entry.action_type {
        ActionType::Move | ActionType::Rename => {
            if let Some(dst) = &entry.dst_path {
                std::fs::rename(dst, &entry.src_path)
                    .map_err(|e| NexusError::UndoFailed(e.to_string()))?;
            }
        }
        ActionType::Trash => {
            if let Some(trash_path) = &entry.dst_path {
                if let Some(parent) = Path::new(&entry.src_path).parent() {
                    std::fs::create_dir_all(parent)
                        .map_err(|e| NexusError::UndoFailed(e.to_string()))?;
                }
                std::fs::rename(trash_path, &entry.src_path)
                    .map_err(|e| NexusError::UndoFailed(e.to_string()))?;
            }
        }
        ActionType::Mkdir => {
            // Only remove if empty to avoid data loss; ignore the error intentionally.
            let _ = std::fs::remove_dir(&entry.src_path);
        }
    }
    Ok(())
}

// ── Dedup ────────────────────────────────────────────────────────────────────

pub fn find_duplicates(files: Vec<ClassifiedFile>) -> Result<Vec<DuplicateGroup>, NexusError> {
    let scanned: Vec<ScannedFile> = files.iter().map(ffi_to_scanned).collect();
    let refs: Vec<&ScannedFile> = scanned.iter().collect();
    let groups = dedup::find_duplicates(&refs);
    Ok(groups
        .into_iter()
        .map(|g| DuplicateGroup {
            file_paths: g
                .file_paths
                .iter()
                .map(|p| p.to_string_lossy().into_owned())
                .collect(),
            duplicate_type: format!("{:?}", g.duplicate_type),
            confidence: g.confidence,
        })
        .collect())
}

// ── History ──────────────────────────────────────────────────────────────────

pub fn get_history(db_path: String, since_ms: i64) -> Result<Vec<HistoryEntry>, NexusError> {
    let db = open_db(&db_path)?;
    let entries = db.list(since_ms, 500)?;
    Ok(entries
        .into_iter()
        .map(|e| HistoryEntry {
            action_id: e.action_id,
            action_type: e.action_type.to_string(),
            src_path: e.src_path,
            dst_path: e.dst_path,
            timestamp_ms: e.timestamp_ms,
            undone: e.undone,
        })
        .collect())
}

// ── Search ───────────────────────────────────────────────────────────────────

pub fn search_files(
    files: Vec<ClassifiedFile>,
    query: String,
    category_filter: Option<String>,
) -> Vec<ClassifiedFile> {
    let q = query.to_lowercase();
    files
        .into_iter()
        .filter(|f| {
            let name_match = q.is_empty()
                || f.name.to_lowercase().contains(&q)
                || f.path.to_lowercase().contains(&q);
            let cat_match = category_filter
                .as_ref()
                .is_none_or(|c| f.category.eq_ignore_ascii_case(c));
            name_match && cat_match
        })
        .collect()
}

// ── Suggestions ──────────────────────────────────────────────────────────────

pub fn get_suggestions(files: Vec<ClassifiedFile>) -> Vec<OrganizeSuggestion> {
    files
        .into_iter()
        .filter(|f| f.confidence >= 70.0)
        .map(|f| OrganizeSuggestion {
            file_path: f.path,
            file_name: f.name,
            suggested_folder: f.suggested_folder,
            suggested_name: f.suggested_name,
            category: f.category,
            subcategory: f.subcategory,
            confidence: f.confidence,
            reason: f.reason,
        })
        .collect()
}

pub fn apply_suggestion(
    suggestion: OrganizeSuggestion,
    db_path: String,
) -> Result<String, NexusError> {
    let dst = format!(
        "{}/{}",
        suggestion.suggested_folder, suggestion.suggested_name
    );
    move_file(suggestion.file_path, dst, db_path)
}

// ─── Tests ────────────────────────────────────────────────────────────────────

#[cfg(test)]
mod tests {
    use super::*;
    use std::fs;
    use tempfile::TempDir;

    fn tmp_db(dir: &TempDir) -> String {
        dir.path().join("test.db").to_string_lossy().into_owned()
    }

    #[test]
    fn scan_current_dir_returns_files() {
        let results = scan_and_classify(".".to_string()).unwrap();
        assert!(
            !results.is_empty(),
            "should find at least some files in the workspace"
        );
    }

    #[test]
    fn core_version_is_semver() {
        let v = core_version();
        assert!(v.contains('.'), "version should be semver-like");
    }

    #[test]
    fn move_file_moves_and_records() {
        let dir = TempDir::new().unwrap();
        let src = dir.path().join("a.txt");
        let dst = dir.path().join("sub").join("a.txt");
        fs::write(&src, b"hello").unwrap();

        let action_id = move_file(
            src.to_string_lossy().into_owned(),
            dst.to_string_lossy().into_owned(),
            tmp_db(&dir),
        )
        .unwrap();

        assert!(!src.exists());
        assert!(dst.exists());
        assert!(!action_id.is_empty());
    }

    #[test]
    fn undo_action_after_move_restores_file() {
        let dir = TempDir::new().unwrap();
        let src = dir.path().join("b.txt");
        let dst = dir.path().join("b_moved.txt");
        fs::write(&src, b"data").unwrap();
        let db = tmp_db(&dir);

        let action_id = move_file(
            src.to_string_lossy().into_owned(),
            dst.to_string_lossy().into_owned(),
            db.clone(),
        )
        .unwrap();

        undo_action(action_id, db).unwrap();
        assert!(src.exists());
        assert!(!dst.exists());
    }

    #[test]
    fn trash_file_moves_to_trash_dir() {
        let dir = TempDir::new().unwrap();
        let file = dir.path().join("c.txt");
        let trash = dir.path().join(".trash");
        fs::write(&file, b"trash me").unwrap();

        trash_file(
            file.to_string_lossy().into_owned(),
            trash.to_string_lossy().into_owned(),
            tmp_db(&dir),
        )
        .unwrap();

        assert!(!file.exists());
        assert!(trash.exists());
        let entries: Vec<_> = fs::read_dir(&trash).unwrap().collect();
        assert_eq!(entries.len(), 1);
    }

    #[test]
    fn search_files_filters_by_name() {
        let files = vec![
            make_cf("photo.jpg", "/sdcard/photo.jpg", "Images"),
            make_cf("invoice.pdf", "/sdcard/invoice.pdf", "Finance"),
            make_cf("photo2.png", "/sdcard/photo2.png", "Images"),
        ];
        let results = search_files(files, "photo".to_string(), None);
        assert_eq!(results.len(), 2);
    }

    #[test]
    fn search_files_empty_query_returns_all() {
        let files = vec![
            make_cf("a.jpg", "/a.jpg", "Images"),
            make_cf("b.pdf", "/b.pdf", "Documents"),
        ];
        let results = search_files(files, String::new(), None);
        assert_eq!(results.len(), 2);
    }

    #[test]
    fn get_suggestions_filters_low_confidence() {
        let files = vec![
            make_cf_conf("a.jpg", "/a.jpg", "Images", 95.0),
            make_cf_conf("b.xyz", "/b.xyz", "Other", 45.0),
            make_cf_conf("c.pdf", "/c.pdf", "Documents", 70.0),
        ];
        let sugs = get_suggestions(files);
        assert_eq!(sugs.len(), 2);
    }

    #[test]
    fn find_duplicates_via_core() {
        let dir = TempDir::new().unwrap();
        let f1 = dir.path().join("dup1.txt");
        let f2 = dir.path().join("dup2.txt");
        fs::write(&f1, b"same content").unwrap();
        fs::write(&f2, b"same content").unwrap();

        let scanned_files = vec![
            make_cf_path(f1.to_string_lossy().as_ref()),
            make_cf_path(f2.to_string_lossy().as_ref()),
        ];
        let groups = find_duplicates(scanned_files).unwrap();
        assert_eq!(groups.len(), 1);
        assert_eq!(groups[0].duplicate_type, "ExactHash");
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    fn make_cf(name: &str, path: &str, category: &str) -> ClassifiedFile {
        make_cf_conf(name, path, category, 90.0)
    }

    fn make_cf_conf(name: &str, path: &str, category: &str, conf: f32) -> ClassifiedFile {
        let ext = name.rsplit('.').next().map(|s| s.to_string());
        ClassifiedFile {
            path: path.to_string(),
            name: name.to_string(),
            extension: ext,
            size_bytes: 1024,
            modified_ms: 0,
            category: category.to_string(),
            subcategory: None,
            suggested_folder: format!("{}/default", category),
            suggested_name: name.to_string(),
            confidence: conf,
            reason: "test".to_string(),
        }
    }

    fn make_cf_path(path: &str) -> ClassifiedFile {
        let name = std::path::Path::new(path)
            .file_name()
            .map(|n| n.to_string_lossy().into_owned())
            .unwrap_or_default();
        make_cf(&name, path, "Documents")
    }
}
