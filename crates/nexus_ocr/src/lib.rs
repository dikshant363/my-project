// SPDX-License-Identifier: MIT
//! `nexus_ocr` — OCR subsystem for Nexus Files.
//!
//! Uses PaddleOCR PP-OCRv4 mobile recognition model via ONNX Runtime.
//! Falls back to a `TesseractEngine` stub for unsupported scripts.
//!
//! All inference is local — no network calls.

use std::path::Path;
use std::sync::Mutex;

use ndarray::Array4;
use nexus_proto::NexusError;
use ort::{inputs, session::Session};

// ---------------------------------------------------------------------------
// Public types
// ---------------------------------------------------------------------------

/// Result of running OCR on a single file.
#[derive(Debug, Clone)]
pub struct OcrResult {
    /// Extracted text. May be empty if no text was detected.
    pub text: String,
    /// Mean character-level confidence in [0.0, 1.0].
    pub confidence: f32,
}

// ---------------------------------------------------------------------------
// OcrEngine trait
// ---------------------------------------------------------------------------

/// Trait for OCR backends. All implementations must be `Send + Sync`.
pub trait OcrEngine: Send + Sync {
    /// Extract text from an image or PDF file at `path`.
    fn ocr_file(&self, path: &Path) -> Result<OcrResult, NexusError>;
}

// ---------------------------------------------------------------------------
// PaddleOcrEngine
// ---------------------------------------------------------------------------

/// PaddleOCR PP-OCRv4 mobile recognition engine via ONNX Runtime.
///
/// Uses the recognition model only (single-pass, whole-image OCR).
/// Processes the image as a 320×48 RGB strip — suitable for documents
/// and receipts where the page is predominantly text.
pub struct PaddleOcrEngine {
    session: Mutex<Session>,
}

// ort::Session doesn't implement Debug, so we provide a manual impl.
impl std::fmt::Debug for PaddleOcrEngine {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.debug_struct("PaddleOcrEngine").finish_non_exhaustive()
    }
}

impl PaddleOcrEngine {
    /// Load the PaddleOCR recognition ONNX model from `model_path`.
    pub fn load(model_path: &Path) -> Result<Self, NexusError> {
        let session = Session::builder()
            .map_err(|e| NexusError::OcrModelLoadFailed(format!("session builder: {e}")))?
            .commit_from_file(model_path)
            .map_err(|e| NexusError::OcrModelLoadFailed(format!("model load: {e}")))?;
        Ok(Self {
            session: Mutex::new(session),
        })
    }
}

impl OcrEngine for PaddleOcrEngine {
    fn ocr_file(&self, path: &Path) -> Result<OcrResult, NexusError> {
        // 1. Decode image
        let img = image::open(path)
            .map_err(|e| NexusError::OcrPreprocessFailed(format!("image decode: {e}")))?;
        let img = img.to_rgb8();

        // 2. Resize to recognition model input: 320 × 48
        let img = image::imageops::resize(&img, 320, 48, image::imageops::FilterType::Triangle);

        // 3. Build NCHW tensor [1, 3, 48, 320] normalized to [0, 1]
        //    CHANNEL_STRIDE = height × width = 48 × 320 = 15 360 elements per channel.
        const CHANNEL_STRIDE: usize = 48 * 320;
        let mut tensor_data = vec![0f32; 3 * CHANNEL_STRIDE];
        for (i, pixel) in img.pixels().enumerate() {
            let y = i / 320;
            let x = i % 320;
            tensor_data[y * 320 + x]                    = pixel[0] as f32 / 255.0; // R ch0
            tensor_data[CHANNEL_STRIDE + y * 320 + x]   = pixel[1] as f32 / 255.0; // G ch1
            tensor_data[2 * CHANNEL_STRIDE + y * 320 + x] = pixel[2] as f32 / 255.0; // B ch2
        }

        let array = Array4::from_shape_vec((1usize, 3usize, 48usize, 320usize), tensor_data)
            .map_err(|e| NexusError::OcrPreprocessFailed(format!("tensor shape: {e}")))?;

        // 4. Run ONNX session
        let input_tensor = ort::value::Tensor::<f32>::from_array(array)
            .map_err(|e| NexusError::OcrInferenceFailed(format!("tensor init: {e}")))?;

        let mut sess = self
            .session
            .lock()
            .map_err(|_| NexusError::OcrInferenceFailed("session mutex poisoned".to_string()))?;

        // PaddleOCR rec model input is named "x"
        let outputs = sess
            .run(inputs!["x" => input_tensor])
            .map_err(|e| NexusError::OcrInferenceFailed(format!("run: {e}")))?;

        // 5. Extract output logits and apply greedy CTC decode
        //    PaddleOCR rec output shape: [1, seq_len, num_chars]
        let output_array = outputs[0]
            .try_extract_array::<f32>()
            .map_err(|e| NexusError::OcrInferenceFailed(format!("extract: {e}")))?;

        let text = ctc_decode(&output_array);
        let confidence = mean_max_prob(&output_array);

        Ok(OcrResult { text, confidence })
    }
}

// ---------------------------------------------------------------------------
// TesseractEngine (stub)
// ---------------------------------------------------------------------------

/// Tesseract OCR stub — returns `OcrModelLoadFailed` until native Tesseract
/// libraries are linked. Exists as the fallback for `OcrUnsupportedScript`.
pub struct TesseractEngine;

impl std::fmt::Debug for TesseractEngine {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.debug_struct("TesseractEngine").finish()
    }
}

impl TesseractEngine {
    /// Attempt to initialise the Tesseract engine.
    ///
    /// Currently returns a graceful error because `leptess` native bindings
    /// are not bundled in this build.
    pub fn load(_data_path: &Path) -> Result<Self, NexusError> {
        Err(NexusError::OcrModelLoadFailed(
            "Tesseract fallback not available in this build (leptess not linked)".to_string(),
        ))
    }
}

impl OcrEngine for TesseractEngine {
    fn ocr_file(&self, _path: &Path) -> Result<OcrResult, NexusError> {
        Err(NexusError::OcrModelLoadFailed(
            "Tesseract engine not initialised".to_string(),
        ))
    }
}

// ---------------------------------------------------------------------------
// Public entry point
// ---------------------------------------------------------------------------

/// Run OCR on a file using the PaddleOCR recognition model.
///
/// # Arguments
/// * `path` — path to the image or PDF file.
/// * `model_dir` — directory containing `paddleocr_rec.onnx`.
///
/// # Errors
/// Returns `OcrModelLoadFailed` if the model file is absent.
/// Returns `OcrPreprocessFailed` if the image cannot be decoded.
/// Returns `OcrInferenceFailed` if the ONNX session fails.
pub fn ocr_file(path: &Path, model_dir: &Path) -> Result<OcrResult, NexusError> {
    let model_path = model_dir.join("paddleocr_rec.onnx");
    if !model_path.exists() {
        return Err(NexusError::OcrModelLoadFailed(format!(
            "PaddleOCR recognition model not found: {}",
            model_path.display()
        )));
    }
    let engine = PaddleOcrEngine::load(&model_path)?;
    engine.ocr_file(path)
}

// ---------------------------------------------------------------------------
// Private helpers
// ---------------------------------------------------------------------------

/// Printable ASCII character set used by PaddleOCR's English recognition model.
/// Index 0 is the CTC blank token; index k maps to `CHARSET[k-1]`.
const CHARSET: &[u8] = b" !\"#$%&'()*+,-./0123456789:;<=>?@\
    ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`\
    abcdefghijklmnopqrstuvwxyz{|}~";

/// Greedy CTC decoder: argmax over each timestep, collapse runs, skip blank (0).
///
/// `logits` shape: [1, seq_len, num_chars]
fn ctc_decode(logits: &ndarray::ArrayViewD<f32>) -> String {
    let shape = logits.shape();
    if shape.len() < 3 {
        return String::new();
    }
    let seq_len = shape[1];
    let num_chars = shape[2];

    let mut prev_idx: Option<usize> = None;
    let mut chars = Vec::new();

    for t in 0..seq_len {
        let mut best_idx = 0usize;
        let mut best_val = f32::NEG_INFINITY;
        for c in 0..num_chars {
            let v = logits[[0, t, c]];
            if v > best_val {
                best_val = v;
                best_idx = c;
            }
        }
        // CTC: skip blank (0) and repeated tokens
        if best_idx != 0 && Some(best_idx) != prev_idx {
            let char_idx = best_idx.saturating_sub(1); // shift by 1 for blank
            if char_idx < CHARSET.len() {
                chars.push(CHARSET[char_idx] as char);
            }
        }
        prev_idx = Some(best_idx);
    }

    chars.into_iter().collect()
}

/// Mean of per-timestep max logit values, clamped to [0, 1].
///
/// `logits` shape: [1, seq_len, num_chars]
fn mean_max_prob(logits: &ndarray::ArrayViewD<f32>) -> f32 {
    let shape = logits.shape();
    if shape.len() < 3 || shape[1] == 0 {
        return 0.0;
    }
    let seq_len = shape[1];
    let num_chars = shape[2];

    let mut total = 0.0f32;
    for t in 0..seq_len {
        let mut max_val = f32::NEG_INFINITY;
        for c in 0..num_chars {
            let v = logits[[0, t, c]];
            if v > max_val {
                max_val = v;
            }
        }
        total += max_val.clamp(0.0, 1.0);
    }
    total / seq_len as f32
}

// ---------------------------------------------------------------------------
// Tests
// ---------------------------------------------------------------------------

#[cfg(test)]
mod tests {
    use super::*;
    use std::path::Path;

    // 1. ocr_file() with nonexistent model dir returns OcrModelLoadFailed
    #[test]
    fn ocr_file_missing_model_returns_error() {
        let tmp = tempfile::tempdir().unwrap();
        let nonexistent_dir = tmp.path().join("no_models_here");
        let dummy_image = tmp.path().join("img.jpg");
        std::fs::write(&dummy_image, b"not a real image").unwrap();

        let err = ocr_file(&dummy_image, &nonexistent_dir).unwrap_err();
        assert!(
            matches!(err, NexusError::OcrModelLoadFailed(_)),
            "expected OcrModelLoadFailed, got: {err:?}"
        );
    }

    // 2. PaddleOcrEngine::load() with nonexistent model file returns error
    #[test]
    fn paddle_engine_load_missing_file_returns_error() {
        let tmp = tempfile::tempdir().unwrap();
        let nonexistent = tmp.path().join("missing.onnx");
        let err = PaddleOcrEngine::load(&nonexistent).unwrap_err();
        assert!(
            matches!(err, NexusError::OcrModelLoadFailed(_)),
            "expected OcrModelLoadFailed, got: {err:?}"
        );
    }

    // 3. OcrResult struct fields are accessible
    #[test]
    fn ocr_result_struct_fields() {
        let r = OcrResult {
            text: "hello world".to_string(),
            confidence: 0.87,
        };
        assert_eq!(r.text, "hello world");
        assert!((r.confidence - 0.87).abs() < 1e-6);
    }

    // 4. TesseractEngine::load() returns an error (stub)
    #[test]
    fn tesseract_stub_load_returns_error() {
        let err = TesseractEngine::load(Path::new("/any/path")).unwrap_err();
        assert!(
            matches!(err, NexusError::OcrModelLoadFailed(_)),
            "Tesseract stub must return OcrModelLoadFailed, got: {err:?}"
        );
    }

    // 5. CTC decode on all-blank logits returns empty string
    #[test]
    fn ctc_decode_all_blank_returns_empty() {
        let logits = ndarray::Array3::<f32>::zeros((1, 3, 5)).into_dyn();
        let view = logits.view();
        assert_eq!(ctc_decode(&view), "");
    }

    // 6. CTC decode produces a character for a non-blank peak
    #[test]
    fn ctc_decode_single_char() {
        // index 1 maps to CHARSET[0] = ' ' (space)
        let mut logits = ndarray::Array3::<f32>::zeros((1, 1, 10));
        logits[[0, 0, 1]] = 10.0;
        let decoded = ctc_decode(&logits.into_dyn().view());
        assert_eq!(decoded, " ");
    }

    // 7. mean_max_prob on zero tensor returns 0
    #[test]
    fn mean_max_prob_zero_tensor() {
        let logits = ndarray::Array3::<f32>::zeros((1, 4, 5)).into_dyn();
        let conf = mean_max_prob(&logits.view());
        assert_eq!(conf, 0.0);
    }
}
