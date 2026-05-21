// Allow clippy lints that fire in the UniFFI-generated scaffolding included below.
// The generated code (nexus.uniffi.rs) is not under our control.
#![allow(clippy::empty_line_after_doc_comments)]

// The ClassifiedFile struct must be defined before including the scaffolding,
// because `#[::uniffi::udl_derive(Record)]` is an attribute macro that consumes
// the struct declaration in the generated scaffolding and emits only the FFI impl.
// Defining it here makes it available both to the scaffolding and to our own code.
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

uniffi::include_scaffolding!("nexus");

use nexus_classifier::RuleClassifier;
use nexus_proto::{FileClassifier, FileScanner, NexusError, ProgressSink};
use nexus_scanner::WalkDirScanner;
use std::path::Path;

struct NoopProgress;

impl ProgressSink for NoopProgress {
    fn on_progress(&self, _scanned: usize, _total: usize) {}
}

pub fn scan_and_classify(root: String) -> Result<Vec<ClassifiedFile>, NexusError> {
    let scanner = WalkDirScanner;
    let classifier = RuleClassifier::new();
    let files = scanner.scan(Path::new(&root), &NoopProgress)?;
    Ok(files
        .into_iter()
        .map(|f| {
            let c = classifier.classify(&f);
            ClassifiedFile {
                path: f.path.to_string_lossy().into_owned(),
                name: f.name.clone(),
                extension: f.extension.clone(),
                size_bytes: f.size_bytes,
                modified_ms: f.modified_ms,
                category: format!("{:?}", c.category),
                subcategory: c.subcategory,
                suggested_folder: c.suggested_folder,
                suggested_name: c.suggested_name,
                confidence: c.confidence,
                reason: c.reason,
            }
        })
        .collect())
}

pub fn core_version() -> String {
    env!("CARGO_PKG_VERSION").to_owned()
}

#[cfg(test)]
mod tests {
    use super::*;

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
}
