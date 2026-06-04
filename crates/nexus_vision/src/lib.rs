// SPDX-License-Identifier: MIT
//! `nexus_vision` — Image embedding subsystem for Nexus Files.
//!
//! Wraps MobileCLIP-S0 ONNX to produce 512-dim L2-normalised image embeddings.
//! Used by `nexus_dedup` (visual similarity, Pass 4) and by semantic image search.
//!
//! Key spec facts (decision #30 in the Phase 4a autoplan review):
//! - Input shape: NCHW [1, 3, **256**, 256] — NOT 224.
//! - Output dimensionality: 512.
//! - CLIP normalisation mean/std applied before inference.
//! - Embeddings are L2-normalised; cosine similarity == dot product.

use std::path::Path;
use std::sync::Mutex;

use ndarray::Array4;
use nexus_proto::NexusError;
use ort::{inputs, session::Session};

// ---------------------------------------------------------------------------
// VisionModel trait
// ---------------------------------------------------------------------------

/// Trait for image embedding backends. All implementations must be `Send + Sync`.
pub trait VisionModel: Send + Sync {
    /// Embed an image file into a fixed-dimensional L2-normalised vector.
    fn embed_image(&self, path: &Path) -> Result<Vec<f32>, NexusError>;

    /// Dimensionality of the output embedding vector.
    fn dims(&self) -> usize;
}

// ---------------------------------------------------------------------------
// MobileClipEngine
// ---------------------------------------------------------------------------

/// MobileCLIP-S0 image embedding engine using ONNX Runtime.
///
/// The model is loaded once and held behind a `Mutex` (ONNX Runtime sessions
/// require `&mut self` for `run()`).
pub struct MobileClipEngine {
    session: Mutex<Session>,
}

/// CLIP normalisation constants for MobileCLIP-S0.
/// These are the canonical values from the CLIP paper/OpenAI implementation.
/// The extra decimal digits are intentional — they are truncated to the nearest
/// f32 at compile time, and rounding here would introduce silent bias.
#[allow(clippy::excessive_precision)]
const CLIP_MEAN: [f32; 3] = [0.48145466, 0.4578275, 0.40821073];
#[allow(clippy::excessive_precision)]
const CLIP_STD: [f32; 3] = [0.26862954, 0.26130258, 0.27577711];

/// MobileCLIP-S0 output dimensionality.
pub const MOBILECLIP_DIMS: usize = 512;

/// Required spatial size (both width and height).
pub const MOBILECLIP_SIZE: u32 = 256;

// ort::Session doesn't implement Debug, so we provide a manual impl.
impl std::fmt::Debug for MobileClipEngine {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.debug_struct("MobileClipEngine").finish_non_exhaustive()
    }
}

impl MobileClipEngine {
    /// Load the MobileCLIP-S0 ONNX model from `model_path`.
    ///
    /// Returns `VisionModelLoadFailed` if the file does not exist or the
    /// ONNX session cannot be constructed.
    pub fn load(model_path: &Path) -> Result<Self, NexusError> {
        let session = Session::builder()
            .map_err(|e| NexusError::VisionModelLoadFailed(format!("session builder: {e}")))?
            .commit_from_file(model_path)
            .map_err(|e| NexusError::VisionModelLoadFailed(format!("model load: {e}")))?;
        Ok(Self {
            session: Mutex::new(session),
        })
    }
}

impl VisionModel for MobileClipEngine {
    fn embed_image(&self, path: &Path) -> Result<Vec<f32>, NexusError> {
        // 1. Decode image and convert to RGB
        let img = image::open(path)
            .map_err(|e| NexusError::VisionInferenceFailed(format!("image decode: {e}")))?;
        let img = img.to_rgb8();

        // 2. Resize to 256 × 256 (decision #30: must be 256, not 224)
        let img = image::imageops::resize(
            &img,
            MOBILECLIP_SIZE,
            MOBILECLIP_SIZE,
            image::imageops::FilterType::Triangle,
        );

        // 3. Build NCHW tensor [1, 3, 256, 256] with CLIP normalisation
        let size = MOBILECLIP_SIZE as usize;
        let mut tensor_data = vec![0f32; 3 * size * size];
        for (i, pixel) in img.pixels().enumerate() {
            let y = i / size;
            let x = i % size;
            for c in 0..3 {
                let norm = (pixel[c] as f32 / 255.0 - CLIP_MEAN[c]) / CLIP_STD[c];
                tensor_data[c * size * size + y * size + x] = norm;
            }
        }

        let array = Array4::from_shape_vec((1usize, 3usize, size, size), tensor_data)
            .map_err(|e| NexusError::VisionInferenceFailed(format!("tensor shape: {e}")))?;

        // 4. Run ONNX session
        let input_tensor = ort::value::Tensor::<f32>::from_array(array)
            .map_err(|e| NexusError::VisionInferenceFailed(format!("tensor init: {e}")))?;

        let mut sess = self
            .session
            .lock()
            .map_err(|_| NexusError::VisionInferenceFailed("session mutex poisoned".to_string()))?;

        // MobileCLIP-S0 image input is named "image"
        let outputs = sess
            .run(inputs!["image" => input_tensor])
            .map_err(|e| NexusError::VisionInferenceFailed(format!("run: {e}")))?;

        // 5. Extract flat output vector and L2-normalise
        let output_array = outputs[0]
            .try_extract_array::<f32>()
            .map_err(|e| NexusError::VisionInferenceFailed(format!("extract: {e}")))?;

        let raw: Vec<f32> = output_array.iter().copied().collect();

        // L2 normalise so cosine similarity == dot product
        let norm = raw.iter().map(|x| x * x).sum::<f32>().sqrt().max(1e-12);
        Ok(raw.into_iter().map(|x| x / norm).collect())
    }

    fn dims(&self) -> usize {
        MOBILECLIP_DIMS
    }
}

// ---------------------------------------------------------------------------
// Public entry point
// ---------------------------------------------------------------------------

/// Embed an image using MobileCLIP-S0, returning a 512-dim L2-normalised vector.
///
/// # Arguments
/// * `path` — path to the image file (JPEG / PNG / WebP / etc.).
/// * `model_path` — path to `mobileclip_s0.onnx`.
///
/// # Errors
/// Returns `VisionModelLoadFailed` if the model file is absent.
/// Returns `VisionInferenceFailed` if decoding or inference fails.
pub fn embed_image(path: &Path, model_path: &Path) -> Result<Vec<f32>, NexusError> {
    if !model_path.exists() {
        return Err(NexusError::VisionModelLoadFailed(format!(
            "MobileCLIP-S0 model not found: {}",
            model_path.display()
        )));
    }
    let engine = MobileClipEngine::load(model_path)?;
    engine.embed_image(path)
}

// ---------------------------------------------------------------------------
// Tests
// ---------------------------------------------------------------------------

#[cfg(test)]
mod tests {
    use super::*;

    // 1. embed_image() with nonexistent model returns VisionModelLoadFailed
    #[test]
    fn embed_image_missing_model_returns_error() {
        let tmp = tempfile::tempdir().unwrap();
        let img_path = tmp.path().join("test.png");
        // Write a minimal 1×1 PNG
        let img = image::RgbImage::new(1, 1);
        img.save(&img_path).unwrap();

        let model_path = tmp.path().join("nonexistent.onnx");
        let err = embed_image(&img_path, &model_path).unwrap_err();
        assert!(
            matches!(err, NexusError::VisionModelLoadFailed(_)),
            "expected VisionModelLoadFailed, got: {err:?}"
        );
    }

    // 2. MobileClipEngine::load() with nonexistent path returns error
    #[test]
    fn mobileclip_load_missing_file_returns_error() {
        let tmp = tempfile::tempdir().unwrap();
        let nonexistent = tmp.path().join("no.onnx");
        let err = MobileClipEngine::load(&nonexistent).unwrap_err();
        assert!(
            matches!(err, NexusError::VisionModelLoadFailed(_)),
            "expected VisionModelLoadFailed, got: {err:?}"
        );
    }

    // 3. MOBILECLIP_DIMS constant is 512
    #[test]
    fn mobileclip_dims_constant() {
        assert_eq!(MOBILECLIP_DIMS, 512);
    }

    // 4. Preprocessing produces a tensor of the correct element count
    //    (exercises the preprocessing logic without calling ONNX)
    #[test]
    fn preprocessing_produces_correct_tensor_size() {
        let img = image::RgbImage::new(100, 100);
        let size = MOBILECLIP_SIZE as usize;

        // Resize to 256×256
        let resized = image::imageops::resize(
            &img,
            MOBILECLIP_SIZE,
            MOBILECLIP_SIZE,
            image::imageops::FilterType::Triangle,
        );

        let mut tensor_data = vec![0f32; 3 * size * size];
        for (i, pixel) in resized.pixels().enumerate() {
            let y = i / size;
            let x = i % size;
            for c in 0..3 {
                let norm = (pixel[c] as f32 / 255.0 - CLIP_MEAN[c]) / CLIP_STD[c];
                tensor_data[c * size * size + y * size + x] = norm;
            }
        }

        assert_eq!(
            tensor_data.len(),
            3 * 256 * 256,
            "tensor must have 3×256×256 elements"
        );

        // Black pixel (0,0,0): normalised channel value = (0.0 - mean) / std
        let expected_r = (0.0 - CLIP_MEAN[0]) / CLIP_STD[0];
        let actual_r = tensor_data[0]; // channel R, pixel (0,0)
        assert!(
            (actual_r - expected_r).abs() < 1e-5,
            "CLIP normalisation incorrect: expected {expected_r:.6}, got {actual_r:.6}"
        );
    }

    // 5. L2 normalisation produces unit-length vector
    #[test]
    fn l2_normalisation_produces_unit_vector() {
        let raw = vec![3.0f32, 4.0]; // L2 norm = 5
        let norm = raw.iter().map(|x| x * x).sum::<f32>().sqrt().max(1e-12);
        let normalised: Vec<f32> = raw.iter().map(|x| x / norm).collect();
        let length: f32 = normalised.iter().map(|x| x * x).sum::<f32>().sqrt();
        assert!(
            (length - 1.0).abs() < 1e-6,
            "normalised vector must have unit length"
        );
    }
}
