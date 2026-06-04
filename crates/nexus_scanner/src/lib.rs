use log::warn;
use nexus_proto::{FileScanner, NexusError, ProgressSink, ScannedFile};
use std::path::Path;
use std::time::UNIX_EPOCH;
use walkdir::WalkDir;

/// Path segments that are always excluded from scanning.
///
/// These directories contain app-private data, OBB expansion files, and
/// Android-managed app media that users neither own nor want reorganised.
/// Hidden directories (any component starting with `.`) are also skipped.
const EXCLUDED_SEGMENTS: &[&str] = &[
    // Android app data directories — never touch these
    "Android/data",
    "Android/obb",
    "Android/media",
    // Legacy hidden cache directories
    ".thumbnails",
    ".Trash",
    ".trash",
    // System noise
    ".android_secure",
    "LOST.DIR",
];

/// Returns `true` if a **file** entry should be skipped during scanning.
///
/// Directory-level pruning is handled earlier by `filter_entry` on the walker.
/// This function is a final defence for files whose parent directories slipped
/// through (e.g. a path containing an excluded segment that was not caught at
/// the directory level because the segment spans a parent → child boundary).
fn should_skip(path: &Path) -> bool {
    let path_str = path.to_string_lossy();
    // Reject excluded directory segments present anywhere in the path.
    for seg in EXCLUDED_SEGMENTS {
        if path_str.contains(seg) {
            return true;
        }
    }
    false
}

/// A scanner that recursively walks a directory tree using `walkdir`.
/// Symlinks are not followed. Permission errors are logged and skipped.
/// App directories, hidden paths, and tiny system files are excluded.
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

        // `filter_entry` prunes entire directory subtrees before descending into them.
        // This avoids walking into Android/data (potentially millions of app files)
        // or hidden directories (.thumbnails, .trash, etc.) at all.
        let walker = WalkDir::new(root)
            .follow_links(false)
            .into_iter()
            .filter_entry(|e| {
                // Always include the root entry itself (depth 0).
                // The root may be a TempDir (.tmpXYZ) in tests or an Android path
                // the user explicitly chose — never prune it.
                if e.depth() == 0 {
                    return true;
                }
                let name = e.file_name().to_string_lossy();
                // Prune hidden directories and files (names starting with '.')
                if name.starts_with('.') {
                    return false;
                }
                // Prune excluded directory subtrees entirely
                if e.file_type().is_dir() {
                    let path_str = e.path().to_string_lossy();
                    if EXCLUDED_SEGMENTS
                        .iter()
                        .any(|seg| path_str.contains(seg))
                    {
                        return false;
                    }
                }
                true
            });

        for entry_result in walker {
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

            // Final path-level guard (catches excluded segments not pruned at dir level).
            if should_skip(&path) {
                continue;
            }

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
    fn excludes_android_data_directory() {
        let tmp = TempDir::new().expect("tempdir");
        let root = tmp.path();
        // Mimic Android external storage layout
        let android_data = root.join("Android").join("data").join("com.someapp");
        fs::create_dir_all(&android_data).expect("create Android/data");
        fs::write(android_data.join("secret.db"), b"app private data that must be skipped")
            .expect("write app db");
        // A real user file that SHOULD be found
        let pics = root.join("Pictures");
        fs::create_dir_all(&pics).expect("create Pictures");
        fs::write(pics.join("photo.jpg"), b"fake jpeg content here").expect("write photo");

        let scanner = WalkDirScanner;
        let results = scanner.scan(root, &NoopProgress).expect("scan");
        let names: Vec<&str> = results.iter().map(|f| f.name.as_str()).collect();
        assert!(names.contains(&"photo.jpg"), "user photo should be included");
        assert!(!names.contains(&"secret.db"), "app-private file must be excluded");
    }

    #[test]
    fn excludes_hidden_files_and_directories() {
        let tmp = TempDir::new().expect("tempdir");
        let root = tmp.path();
        // Hidden dir (e.g. .thumbnails) — must be pruned
        let hidden_dir = root.join(".thumbnails");
        fs::create_dir_all(&hidden_dir).expect("create .thumbnails");
        fs::write(hidden_dir.join("thumb.jpg"), b"cached thumbnail bytes here").expect("write thumb");
        // Hidden file at root level
        fs::write(root.join(".nomedia"), b"").expect("write .nomedia");
        // A normal file that should be found
        fs::write(root.join("resume.pdf"), b"my resume content goes here").expect("write pdf");

        let scanner = WalkDirScanner;
        let results = scanner.scan(root, &NoopProgress).expect("scan");
        let names: Vec<&str> = results.iter().map(|f| f.name.as_str()).collect();
        assert!(names.contains(&"resume.pdf"), "normal file should be included");
        assert!(!names.iter().any(|n| *n == "thumb.jpg"), ".thumbnails content must be excluded");
        assert!(!names.iter().any(|n| *n == ".nomedia"), "hidden files must be excluded");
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

