use log::warn;
use nexus_proto::{FileScanner, NexusError, ProgressSink, ScannedFile};
use std::path::Path;
use std::time::UNIX_EPOCH;
use walkdir::WalkDir;

/// A scanner that recursively walks a directory tree using `walkdir`.
/// Symlinks are not followed. Permission errors are logged and skipped.
pub struct WalkDirScanner;

impl FileScanner for WalkDirScanner {
    fn scan(
        &self,
        root: &Path,
        progress: &dyn ProgressSink,
    ) -> Result<Vec<ScannedFile>, NexusError> {
        if !root.exists() {
            return Err(NexusError::Io(std::io::Error::new(
                std::io::ErrorKind::NotFound,
                format!("root path does not exist: {}", root.display()),
            )));
        }

        let mut files: Vec<ScannedFile> = Vec::new();
        let mut count: usize = 0;

        for entry_result in WalkDir::new(root).follow_links(false) {
            let entry = match entry_result {
                Ok(e) => e,
                Err(err) => {
                    // Check if the underlying IO error is a permission denied; if so, skip.
                    if let Some(io_err) = err.io_error() {
                        if io_err.kind() == std::io::ErrorKind::PermissionDenied {
                            warn!("permission denied, skipping: {:?}", err.path());
                            continue;
                        }
                    }
                    warn!("walk error, skipping: {}", err);
                    continue;
                }
            };

            // Only process files, not directories.
            if !entry.file_type().is_file() {
                continue;
            }

            let path = entry.path().to_path_buf();

            let name = entry.file_name().to_string_lossy().into_owned();

            let extension = path
                .extension()
                .map(|ext| ext.to_string_lossy().to_lowercase());

            let metadata = match entry.metadata() {
                Ok(m) => m,
                Err(err) => {
                    warn!("could not read metadata for {:?}: {}", path, err);
                    continue;
                }
            };

            let size_bytes = metadata.len();

            let modified_ms = metadata
                .modified()
                .ok()
                .and_then(|t| t.duration_since(UNIX_EPOCH).ok())
                .map(|d| d.as_millis() as i64)
                .unwrap_or(0);

            files.push(ScannedFile {
                path,
                name,
                extension,
                size_bytes,
                modified_ms,
            });

            count += 1;
            if count.is_multiple_of(100) {
                progress.on_progress(count, 0);
            }
        }

        files.sort_by(|a, b| a.path.cmp(&b.path));
        Ok(files)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use nexus_proto::ProgressSink;
    use std::fs;
    use tempfile::TempDir;

    struct NoopProgress;
    impl ProgressSink for NoopProgress {
        fn on_progress(&self, _scanned: usize, _total_estimate: usize) {}
    }

    #[test]
    fn happy_path_three_files_two_subdirs() {
        let tmp = TempDir::new().expect("create tempdir");
        let root = tmp.path();

        // Create subdirectory structure.
        let sub1 = root.join("subdir_a");
        let sub2 = root.join("subdir_b").join("nested");
        fs::create_dir_all(&sub1).expect("create sub1");
        fs::create_dir_all(&sub2).expect("create sub2");

        fs::write(sub1.join("alpha.txt"), b"hello").expect("write alpha.txt");
        fs::write(sub1.join("beta.pdf"), b"pdf content").expect("write beta.pdf");
        fs::write(sub2.join("gamma.rs"), b"fn main() {}").expect("write gamma.rs");

        let scanner = WalkDirScanner;
        let results = scanner
            .scan(root, &NoopProgress)
            .expect("scan should succeed");

        assert_eq!(results.len(), 3, "should find exactly 3 files");

        // Verify names are present.
        let names: Vec<&str> = results.iter().map(|f| f.name.as_str()).collect();
        assert!(names.contains(&"alpha.txt"));
        assert!(names.contains(&"beta.pdf"));
        assert!(names.contains(&"gamma.rs"));

        // Verify sizes are non-zero.
        for f in &results {
            assert!(
                f.size_bytes > 0,
                "file {} should have non-zero size",
                f.name
            );
        }

        // Verify extensions are lowercase.
        let exts: Vec<Option<&str>> = results.iter().map(|f| f.extension.as_deref()).collect();
        assert!(exts.contains(&Some("txt")));
        assert!(exts.contains(&Some("pdf")));
        assert!(exts.contains(&Some("rs")));
    }

    #[test]
    fn nonexistent_path_returns_error() {
        let scanner = WalkDirScanner;
        let result = scanner.scan(
            Path::new("/tmp/__nexus_nonexistent_path_xyz__"),
            &NoopProgress,
        );
        assert!(
            matches!(result, Err(NexusError::Io(_))),
            "nonexistent path should return NexusError::Io"
        );
    }
}
