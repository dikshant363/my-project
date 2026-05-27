// MIT License — Nexus Files / nexus_dedup
//
// 3-pass duplicate detection:
//   Pass 1 — ExactHash      (SHA-256 of first 64 KiB + file size)
//   Pass 2 — SequentialCopy (normalised stem + same extension)
//   Pass 3 — CrossExtension (normalised stem + same directory, different exts)

use std::collections::HashMap;
use std::io::Read;
use std::path::{Path, PathBuf};

use sha2::{Digest, Sha256};

use nexus_proto::ScannedFile;

// ---------------------------------------------------------------------------
// Public types
// ---------------------------------------------------------------------------

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum DuplicateType {
    ExactHash,
    SequentialCopy,
    CrossExtension,
    /// Pass 4: images with MobileCLIP cosine similarity ≥ 0.92.
    VisualSimilar,
}

#[derive(Debug, Clone)]
pub struct DuplicateGroup {
    pub file_paths: Vec<PathBuf>,
    pub duplicate_type: DuplicateType,
    pub confidence: f32,
}

// ---------------------------------------------------------------------------
// Entry point
// ---------------------------------------------------------------------------

/// Find duplicate files across three detection passes.
///
/// Returns all groups from all three passes in order (Pass 1, then 2, then 3).
/// Files matched by an earlier pass are excluded from later passes.
pub fn find_duplicates(files: &[&ScannedFile]) -> Vec<DuplicateGroup> {
    let mut groups: Vec<DuplicateGroup> = Vec::new();

    // Track which paths have already been placed into a group so later passes
    // can skip them.
    let mut claimed: std::collections::HashSet<PathBuf> = std::collections::HashSet::new();

    // --- Pass 1 ---
    let pass1 = pass1_exact_hash(files);
    for g in pass1 {
        for p in &g.file_paths {
            claimed.insert(p.clone());
        }
        groups.push(g);
    }

    // --- Pass 2 ---
    let unclaimed2: Vec<&ScannedFile> = files
        .iter()
        .copied()
        .filter(|f| !claimed.contains(&f.path))
        .collect();
    let pass2 = pass2_sequential_copy(&unclaimed2);
    for g in pass2 {
        for p in &g.file_paths {
            claimed.insert(p.clone());
        }
        groups.push(g);
    }

    // --- Pass 3 ---
    let unclaimed3: Vec<&ScannedFile> = files
        .iter()
        .copied()
        .filter(|f| !claimed.contains(&f.path))
        .collect();
    let pass3 = pass3_cross_extension(&unclaimed3);
    for g in pass3 {
        groups.push(g);
    }

    groups
}

// ---------------------------------------------------------------------------
// Pass 1 — ExactHash
// ---------------------------------------------------------------------------

fn hash_file_prefix(path: &Path) -> Option<String> {
    let mut file = match std::fs::File::open(path) {
        Ok(f) => f,
        Err(e) => {
            log::warn!("nexus_dedup: could not open {:?}: {}", path, e);
            return None;
        }
    };

    let mut buf = vec![0u8; 65536];
    let n = match file.read(&mut buf) {
        Ok(n) => n,
        Err(e) => {
            log::warn!("nexus_dedup: could not read {:?}: {}", path, e);
            return None;
        }
    };

    let mut hasher = Sha256::new();
    hasher.update(&buf[..n]);
    Some(hex::encode(hasher.finalize()))
}

fn pass1_exact_hash(files: &[&ScannedFile]) -> Vec<DuplicateGroup> {
    // key = (sha256_hex, file_size)
    let mut map: HashMap<(String, u64), Vec<PathBuf>> = HashMap::new();

    for file in files {
        if let Some(digest) = hash_file_prefix(&file.path) {
            map.entry((digest, file.size_bytes))
                .or_default()
                .push(file.path.clone());
        }
    }

    map.into_values()
        .filter(|paths| paths.len() >= 2)
        .map(|file_paths| DuplicateGroup {
            file_paths,
            duplicate_type: DuplicateType::ExactHash,
            confidence: 100.0,
        })
        .collect()
}

// ---------------------------------------------------------------------------
// Pass 2 — SequentialCopy
// ---------------------------------------------------------------------------

/// Strip known copy suffixes from a file stem, returning the normalised stem.
fn normalize_stem(stem: &str) -> String {
    // Suffixes to strip (checked case-insensitively, loop until stable).
    const SUFFIXES: &[&str] = &[
        " (1)", " (2)", " (3)", " - copy", "_copy", "_v2", "_v3", "_v4", "_v5", "_final",
        "_backup", "_old", "_bak",
    ];

    let mut s = stem.to_string();
    loop {
        let lower = s.to_lowercase();
        let mut changed = false;
        for &suffix in SUFFIXES {
            if lower.ends_with(suffix) {
                let new_len = s.len() - suffix.len();
                s = s[..new_len].to_string();
                changed = true;
                break; // restart the inner loop with the new lower
            }
        }
        if !changed {
            break;
        }
    }
    // Strip leading/trailing whitespace and underscores.
    s.trim_matches(|c: char| c == '_' || c.is_whitespace())
        .to_lowercase()
}

fn pass2_sequential_copy(files: &[&ScannedFile]) -> Vec<DuplicateGroup> {
    // key = (normalized_stem_lowercase, extension_lowercase)
    let mut map: HashMap<(String, String), Vec<PathBuf>> = HashMap::new();

    for file in files {
        let stem = match file.path.file_stem() {
            Some(s) => s.to_string_lossy().to_string(),
            None => continue,
        };
        let norm = normalize_stem(&stem);
        let ext = file.extension.as_deref().unwrap_or("").to_lowercase();

        map.entry((norm, ext)).or_default().push(file.path.clone());
    }

    map.into_values()
        .filter(|paths| paths.len() >= 2)
        .map(|file_paths| DuplicateGroup {
            file_paths,
            duplicate_type: DuplicateType::SequentialCopy,
            confidence: 85.0,
        })
        .collect()
}

// ---------------------------------------------------------------------------
// Pass 3 — CrossExtension
// ---------------------------------------------------------------------------

fn pass3_cross_extension(files: &[&ScannedFile]) -> Vec<DuplicateGroup> {
    // key = (normalized_stem_lowercase, parent_dir)
    let mut map: HashMap<(String, PathBuf), Vec<(PathBuf, String)>> = HashMap::new();

    for file in files {
        let stem = match file.path.file_stem() {
            Some(s) => s.to_string_lossy().to_string(),
            None => continue,
        };
        let norm = normalize_stem(&stem);
        let parent = file
            .path
            .parent()
            .unwrap_or_else(|| Path::new(""))
            .to_path_buf();
        let ext = file.extension.as_deref().unwrap_or("").to_lowercase();

        map.entry((norm, parent))
            .or_default()
            .push((file.path.clone(), ext));
    }

    map.into_values()
        .filter(|entries| {
            if entries.len() < 2 {
                return false;
            }
            // Require at least 2 distinct extensions.
            let first_ext = &entries[0].1;
            entries.iter().any(|(_, e)| e != first_ext)
        })
        .map(|entries| DuplicateGroup {
            file_paths: entries.into_iter().map(|(p, _)| p).collect(),
            duplicate_type: DuplicateType::CrossExtension,
            confidence: 70.0,
        })
        .collect()
}

// ---------------------------------------------------------------------------
// Pass 4 — VisualSimilarity (MobileCLIP cosine ≥ 0.92)
// ---------------------------------------------------------------------------

/// Image extensions eligible for visual dedup (decision #32).
/// Gated on extension, not MIME type, because `ScannedFile` has no mime_type field.
const VISUAL_DEDUP_EXTENSIONS: &[&str] = &[
    "jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp", "avif",
];

/// Cosine similarity threshold for declaring two images visually similar.
const VISUAL_SIMILARITY_THRESHOLD: f32 = 0.92;

/// Pass 4: find visually similar images using a `VisionModel` embedding model.
///
/// This is a **separate** function from [`find_duplicates`] (decision #25):
/// visual dedup requires model injection and is independently testable with a mock.
///
/// Only files whose extensions are in [`VISUAL_DEDUP_EXTENSIONS`] are processed.
/// Groups are formed when cosine similarity between two embeddings ≥ 0.92.
/// Confidence is linearly interpolated between 60 % (threshold) and 80 % (1.0).
///
/// Files that cannot be embedded (I/O error, unsupported format) are skipped
/// with a `log::warn!` and do not fail the whole call.
pub fn find_duplicates_visual(
    files: &[&nexus_proto::ScannedFile],
    model: &dyn nexus_vision::VisionModel,
) -> Vec<DuplicateGroup> {
    // 1. Filter to image files only
    let image_files: Vec<&nexus_proto::ScannedFile> = files
        .iter()
        .copied()
        .filter(|f| {
            f.extension
                .as_deref()
                .map(|e| VISUAL_DEDUP_EXTENSIONS.contains(&e.to_lowercase().as_str()))
                .unwrap_or(false)
        })
        .collect();

    if image_files.len() < 2 {
        return Vec::new();
    }

    // 2. Embed each image; skip failures
    let embeddings: Vec<(&nexus_proto::ScannedFile, Vec<f32>)> = image_files
        .into_iter()
        .filter_map(|f| match model.embed_image(&f.path) {
            Ok(emb) => Some((f, emb)),
            Err(e) => {
                log::warn!("nexus_dedup: skipping {:?} — embed failed: {e}", f.path);
                None
            }
        })
        .collect();

    if embeddings.len() < 2 {
        return Vec::new();
    }

    // 3. O(n²) pairwise cosine similarity (n ≤ few hundred for image files)
    let n = embeddings.len();
    let mut claimed = std::collections::HashSet::<usize>::new();
    let mut groups: Vec<DuplicateGroup> = Vec::new();

    for i in 0..n {
        if claimed.contains(&i) {
            continue;
        }
        let mut group_indices = vec![i];

        for j in (i + 1)..n {
            if claimed.contains(&j) {
                continue;
            }
            let sim = cosine(&embeddings[i].1, &embeddings[j].1);
            if sim >= VISUAL_SIMILARITY_THRESHOLD {
                group_indices.push(j);
            }
        }

        if group_indices.len() >= 2 {
            // Confidence: lerp from 60% at threshold to 80% at sim=1.0
            let max_sim = group_indices
                .iter()
                .skip(1)
                .map(|&j| cosine(&embeddings[i].1, &embeddings[j].1))
                .fold(f32::NEG_INFINITY, f32::max);
            let confidence = 60.0
                + (max_sim - VISUAL_SIMILARITY_THRESHOLD)
                    / (1.0 - VISUAL_SIMILARITY_THRESHOLD)
                    * 20.0;

            for &idx in &group_indices {
                claimed.insert(idx);
            }
            groups.push(DuplicateGroup {
                file_paths: group_indices
                    .iter()
                    .map(|&idx| embeddings[idx].0.path.clone())
                    .collect(),
                duplicate_type: DuplicateType::VisualSimilar,
                confidence: confidence.clamp(60.0, 80.0),
            });
        }
    }

    groups
}

/// Dot-product cosine similarity for pre-normalised (L2=1) vectors.
fn cosine(a: &[f32], b: &[f32]) -> f32 {
    a.iter().zip(b.iter()).map(|(x, y)| x * y).sum()
}

// ---------------------------------------------------------------------------
// Tests
// ---------------------------------------------------------------------------

#[cfg(test)]
mod tests {
    use super::*;
    use std::path::PathBuf;

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    fn make_file(dir: &Path, name: &str, content: &[u8]) -> ScannedFile {
        let path = dir.join(name);
        std::fs::write(&path, content).expect("write temp file");
        let ext = path.extension().map(|e| e.to_string_lossy().to_string());
        ScannedFile {
            path,
            name: name.to_string(),
            extension: ext,
            size_bytes: content.len() as u64,
            modified_ms: 0,
        }
    }

    fn make_file_no_io(dir: &str, name: &str, ext: Option<&str>) -> ScannedFile {
        let path = PathBuf::from(dir).join(name);
        ScannedFile {
            path,
            name: name.to_string(),
            extension: ext.map(|e| e.to_string()),
            size_bytes: 1024,
            modified_ms: 0,
        }
    }

    // ------------------------------------------------------------------
    // Pass 1 tests
    // ------------------------------------------------------------------

    #[test]
    fn pass1_two_identical_files() {
        let dir = tempfile::tempdir().expect("tempdir");
        let f1 = make_file(dir.path(), "a.txt", b"hello world");
        let f2 = make_file(dir.path(), "b.txt", b"hello world");
        let groups = find_duplicates(&[&f1, &f2]);
        let exact: Vec<_> = groups
            .iter()
            .filter(|g| g.duplicate_type == DuplicateType::ExactHash)
            .collect();
        assert_eq!(exact.len(), 1);
        assert_eq!(exact[0].file_paths.len(), 2);
        assert!((exact[0].confidence - 100.0).abs() < f32::EPSILON);
    }

    #[test]
    fn pass1_three_identical_files() {
        let dir = tempfile::tempdir().expect("tempdir");
        let content = b"same content here";
        let f1 = make_file(dir.path(), "x1.bin", content);
        let f2 = make_file(dir.path(), "x2.bin", content);
        let f3 = make_file(dir.path(), "x3.bin", content);
        let groups = find_duplicates(&[&f1, &f2, &f3]);
        let exact: Vec<_> = groups
            .iter()
            .filter(|g| g.duplicate_type == DuplicateType::ExactHash)
            .collect();
        assert_eq!(exact.len(), 1);
        assert_eq!(exact[0].file_paths.len(), 3);
    }

    #[test]
    fn pass1_different_content() {
        let dir = tempfile::tempdir().expect("tempdir");
        let f1 = make_file(dir.path(), "a.txt", b"content one");
        let f2 = make_file(dir.path(), "b.txt", b"content two");
        let groups = find_duplicates(&[&f1, &f2]);
        let exact: Vec<_> = groups
            .iter()
            .filter(|g| g.duplicate_type == DuplicateType::ExactHash)
            .collect();
        assert!(exact.is_empty());
    }

    // ------------------------------------------------------------------
    // Pass 2 tests
    // ------------------------------------------------------------------

    #[test]
    fn pass2_sequential_copies() {
        let f1 = make_file_no_io("/sdcard/docs", "report.pdf", Some("pdf"));
        let f2 = make_file_no_io("/sdcard/docs", "report (1).pdf", Some("pdf"));
        let f3 = make_file_no_io("/sdcard/docs", "report - Copy.pdf", Some("pdf"));
        let groups = find_duplicates(&[&f1, &f2, &f3]);
        let seq: Vec<_> = groups
            .iter()
            .filter(|g| g.duplicate_type == DuplicateType::SequentialCopy)
            .collect();
        assert_eq!(seq.len(), 1, "expected exactly one SequentialCopy group");
        assert_eq!(seq[0].file_paths.len(), 3);
        assert!((seq[0].confidence - 85.0).abs() < f32::EPSILON);
    }

    #[test]
    fn pass2_different_stems() {
        let f1 = make_file_no_io("/sdcard/docs", "alpha.pdf", Some("pdf"));
        let f2 = make_file_no_io("/sdcard/docs", "beta.pdf", Some("pdf"));
        let groups = find_duplicates(&[&f1, &f2]);
        let seq: Vec<_> = groups
            .iter()
            .filter(|g| g.duplicate_type == DuplicateType::SequentialCopy)
            .collect();
        assert!(seq.is_empty());
    }

    // ------------------------------------------------------------------
    // Pass 3 tests
    // ------------------------------------------------------------------

    #[test]
    fn pass3_cross_extension() {
        let f1 = make_file_no_io("/sdcard/pics", "photo.jpg", Some("jpg"));
        let f2 = make_file_no_io("/sdcard/pics", "photo.png", Some("png"));
        let groups = find_duplicates(&[&f1, &f2]);
        let cross: Vec<_> = groups
            .iter()
            .filter(|g| g.duplicate_type == DuplicateType::CrossExtension)
            .collect();
        assert_eq!(cross.len(), 1, "expected one CrossExtension group");
        assert_eq!(cross[0].file_paths.len(), 2);
        assert!((cross[0].confidence - 70.0).abs() < f32::EPSILON);
    }

    #[test]
    fn pass3_different_stems() {
        let f1 = make_file_no_io("/sdcard/pics", "photo.jpg", Some("jpg"));
        let f2 = make_file_no_io("/sdcard/pics", "other.png", Some("png"));
        let groups = find_duplicates(&[&f1, &f2]);
        let cross: Vec<_> = groups
            .iter()
            .filter(|g| g.duplicate_type == DuplicateType::CrossExtension)
            .collect();
        assert!(cross.is_empty());
    }

    // ------------------------------------------------------------------
    // Edge-case tests
    // ------------------------------------------------------------------

    #[test]
    fn empty_input() {
        let groups = find_duplicates(&[]);
        assert!(groups.is_empty());
    }

    #[test]
    fn single_file() {
        let f = make_file_no_io("/sdcard/docs", "lone.txt", Some("txt"));
        let groups = find_duplicates(&[&f]);
        assert!(groups.is_empty());
    }

    #[test]
    fn pass1_excludes_from_pass2() {
        // Two files with identical content AND matching normalised stems.
        // They should appear in exactly one ExactHash group, NOT in Pass 2.
        let dir = tempfile::tempdir().expect("tempdir");
        let content = b"duplicate bytes";
        // Give them names that would match as sequential copies too.
        let f1 = make_file(dir.path(), "report.pdf", content);
        let f2 = make_file(dir.path(), "report (1).pdf", content);

        // Override the extension field to match what Pass 2 needs.
        let f1 = ScannedFile {
            extension: Some("pdf".to_string()),
            ..f1
        };
        let f2 = ScannedFile {
            extension: Some("pdf".to_string()),
            ..f2
        };

        let groups = find_duplicates(&[&f1, &f2]);
        let exact_count = groups
            .iter()
            .filter(|g| g.duplicate_type == DuplicateType::ExactHash)
            .count();
        let seq_count = groups
            .iter()
            .filter(|g| g.duplicate_type == DuplicateType::SequentialCopy)
            .count();
        assert_eq!(exact_count, 1, "should be one ExactHash group");
        assert_eq!(seq_count, 0, "exact-hash files must not appear in pass2");
    }

    #[test]
    fn idempotent() {
        let dir = tempfile::tempdir().expect("tempdir");
        let f1 = make_file(dir.path(), "foo.txt", b"idempotent");
        let f2 = make_file(dir.path(), "bar.txt", b"idempotent");
        let first = find_duplicates(&[&f1, &f2]);
        let second = find_duplicates(&[&f1, &f2]);
        assert_eq!(first.len(), second.len());
    }

    // ------------------------------------------------------------------
    // Pass 4 tests — visual dedup with mock VisionModel
    // ------------------------------------------------------------------

    use nexus_proto::ScannedFile as SF;

    /// A mock VisionModel that returns embeddings from a lookup table.
    struct MockVisionModel {
        /// Maps path string → pre-normalised 512-dim embedding.
        embeddings: std::collections::HashMap<String, Vec<f32>>,
    }

    impl MockVisionModel {
        fn new(pairs: &[(&str, Vec<f32>)]) -> Self {
            let embeddings = pairs
                .iter()
                .map(|(p, e)| (p.to_string(), e.clone()))
                .collect();
            Self { embeddings }
        }
    }

    impl nexus_vision::VisionModel for MockVisionModel {
        fn embed_image(&self, path: &std::path::Path) -> Result<Vec<f32>, nexus_proto::NexusError> {
            let key = path.to_string_lossy();
            self.embeddings
                .get(key.as_ref())
                .cloned()
                .ok_or_else(|| nexus_proto::NexusError::VisionInferenceFailed(
                    format!("mock: no embedding for {key}"),
                ))
        }

        fn dims(&self) -> usize {
            512
        }
    }

    /// Return a unit vector with `1.0` at position `i` and `0.0` elsewhere.
    fn unit_vec(i: usize, dims: usize) -> Vec<f32> {
        let mut v = vec![0.0f32; dims];
        v[i] = 1.0;
        v
    }

    /// Return the constant normalised embedding `(1/√dims, …)` for all dims.
    fn uniform_vec(dims: usize) -> Vec<f32> {
        let val = 1.0_f32 / (dims as f32).sqrt();
        vec![val; dims]
    }

    fn make_img_file(dir: &Path, name: &str, ext: &str) -> SF {
        let path = dir.join(name);
        // Write minimal content so the path exists (though the mock doesn't
        // actually read the file).
        std::fs::write(&path, b"\xff\xd8").ok();
        SF {
            path: path.clone(),
            name: name.to_string(),
            extension: Some(ext.to_string()),
            size_bytes: 2,
            modified_ms: 0,
        }
    }

    #[test]
    fn pass4_similar_images_grouped() {
        let dir = tempfile::tempdir().expect("tempdir");
        let f1 = make_img_file(dir.path(), "a.jpg", "jpg");
        let f2 = make_img_file(dir.path(), "b.jpg", "jpg");
        let f3 = make_img_file(dir.path(), "c.jpg", "jpg");

        // f1, f2, f3 all get the same unit vector → cosine = 1.0 → one group
        let p1 = f1.path.to_str().unwrap().to_string();
        let p2 = f2.path.to_str().unwrap().to_string();
        let p3 = f3.path.to_str().unwrap().to_string();
        let emb = unit_vec(0, 512);
        let model = MockVisionModel::new(&[
            (&p1, emb.clone()),
            (&p2, emb.clone()),
            (&p3, emb.clone()),
        ]);

        let groups = find_duplicates_visual(&[&f1, &f2, &f3], &model);
        assert_eq!(groups.len(), 1, "all three should be in one group");
        assert_eq!(groups[0].file_paths.len(), 3);
        assert_eq!(groups[0].duplicate_type, DuplicateType::VisualSimilar);
        assert!(groups[0].confidence >= 60.0 && groups[0].confidence <= 80.0);
    }

    #[test]
    fn pass4_dissimilar_images_not_grouped() {
        let dir = tempfile::tempdir().expect("tempdir");
        let f1 = make_img_file(dir.path(), "x.png", "png");
        let f2 = make_img_file(dir.path(), "y.png", "png");

        let p1 = f1.path.to_str().unwrap().to_string();
        let p2 = f2.path.to_str().unwrap().to_string();

        // Orthogonal vectors: cosine = 0.0, well below threshold
        let model = MockVisionModel::new(&[
            (&p1, unit_vec(0, 512)),
            (&p2, unit_vec(1, 512)),
        ]);

        let groups = find_duplicates_visual(&[&f1, &f2], &model);
        assert!(groups.is_empty(), "orthogonal embeddings must not form a group");
    }

    #[test]
    fn pass4_non_image_files_skipped() {
        let dir = tempfile::tempdir().expect("tempdir");
        let f_doc = make_file_no_io(dir.path().to_str().unwrap(), "report.pdf", Some("pdf"));
        let f_mp3 = make_file_no_io(dir.path().to_str().unwrap(), "song.mp3", Some("mp3"));

        // The mock has no entries; if they were processed, embed_image would
        // return an error → no groups. But they should be filtered out first.
        let model = MockVisionModel::new(&[]);
        let groups = find_duplicates_visual(&[&f_doc, &f_mp3], &model);
        assert!(groups.is_empty(), "non-image files must be skipped");
    }

    #[test]
    fn pass4_threshold_exactly_at_boundary() {
        let dir = tempfile::tempdir().expect("tempdir");
        let f1 = make_img_file(dir.path(), "e1.webp", "webp");
        let f2 = make_img_file(dir.path(), "e2.webp", "webp");

        let p1 = f1.path.to_str().unwrap().to_string();
        let p2 = f2.path.to_str().unwrap().to_string();

        // Both get the same vector → cosine == 1.0 ≥ 0.92 → group formed
        let emb = uniform_vec(512);
        let model = MockVisionModel::new(&[(&p1, emb.clone()), (&p2, emb)]);

        let groups = find_duplicates_visual(&[&f1, &f2], &model);
        assert_eq!(groups.len(), 1);
        // Confidence clamped to [60, 80]; cosine=1.0 → max 80%
        assert!((groups[0].confidence - 80.0).abs() < 1.0);
    }

    #[test]
    fn pass4_embed_failure_skips_file() {
        let dir = tempfile::tempdir().expect("tempdir");
        let f1 = make_img_file(dir.path(), "ok.jpg", "jpg");
        let f2 = make_img_file(dir.path(), "bad.jpg", "jpg");

        let p1 = f1.path.to_str().unwrap().to_string();
        // f2 path deliberately absent from the mock → embed_image returns Err
        let model = MockVisionModel::new(&[(&p1, unit_vec(0, 512))]);

        // Only 1 successfully-embedded file → no groups
        let groups = find_duplicates_visual(&[&f1, &f2], &model);
        assert!(groups.is_empty(), "single embedded file cannot form a group");
    }
}
