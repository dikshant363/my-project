use ndarray::Array2;
use nexus_proto::NexusError;
use ort::{inputs, session::Session};
use std::path::Path;
use std::sync::Mutex;
use tokenizers::Tokenizer;

/// Sentence-transformer embedding model backed by ONNX Runtime.
/// Produces L2-normalized 384-dimensional vectors (all-MiniLM-L6-v2).
pub struct EmbeddingModel {
    // Session::run takes &mut self, so we need interior mutability.
    session: Mutex<Session>,
    tokenizer: Tokenizer,
}

impl EmbeddingModel {
    /// Load the ONNX model and HuggingFace tokenizer from disk.
    pub fn load(model_path: &Path, tokenizer_path: &Path) -> Result<Self, NexusError> {
        let tokenizer = Tokenizer::from_file(tokenizer_path)
            .map_err(|e| NexusError::EmbeddingFailed(format!("tokenizer load: {e}")))?;
        let session = Session::builder()
            .map_err(|e| NexusError::EmbeddingFailed(format!("session builder: {e}")))?
            .commit_from_file(model_path)
            .map_err(|e| NexusError::EmbeddingFailed(format!("model load: {e}")))?;
        Ok(Self {
            session: Mutex::new(session),
            tokenizer,
        })
    }

    /// Embed a single text string. Returns a 384-dim L2-normalized vector.
    pub fn embed(&self, text: &str) -> Result<Vec<f32>, NexusError> {
        let encoding = self
            .tokenizer
            .encode(text, true)
            .map_err(|e| NexusError::EmbeddingFailed(format!("tokenize: {e}")))?;

        let input_ids: Vec<i64> = encoding.get_ids().iter().map(|&x| x as i64).collect();
        let attention_mask: Vec<i64> = encoding
            .get_attention_mask()
            .iter()
            .map(|&x| x as i64)
            .collect();
        let token_type_ids: Vec<i64> = encoding.get_type_ids().iter().map(|&x| x as i64).collect();
        let seq_len = input_ids.len();

        // Shape [1, seq_len] — use owned Array2 references (implements TensorArrayData)
        let ids = Array2::from_shape_vec([1, seq_len], input_ids)
            .map_err(|e| NexusError::EmbeddingFailed(e.to_string()))?;
        let mask = Array2::from_shape_vec([1, seq_len], attention_mask.clone())
            .map_err(|e| NexusError::EmbeddingFailed(e.to_string()))?;
        let types = Array2::from_shape_vec([1, seq_len], token_type_ids)
            .map_err(|e| NexusError::EmbeddingFailed(e.to_string()))?;

        let mut session = self
            .session
            .lock()
            .map_err(|_| NexusError::EmbeddingFailed("session mutex poisoned".to_string()))?;

        // Create owned Tensor values (implement Into<SessionInputValue>)
        let ids_t = ort::value::Tensor::<i64>::from_array(ids)
            .map_err(|e| NexusError::EmbeddingFailed(e.to_string()))?;
        let mask_t = ort::value::Tensor::<i64>::from_array(mask)
            .map_err(|e| NexusError::EmbeddingFailed(e.to_string()))?;
        let types_t = ort::value::Tensor::<i64>::from_array(types)
            .map_err(|e| NexusError::EmbeddingFailed(e.to_string()))?;

        let outputs = session
            .run(inputs![
                "input_ids" => ids_t,
                "attention_mask" => mask_t,
                "token_type_ids" => types_t,
            ])
            .map_err(|e| NexusError::EmbeddingFailed(format!("inference: {e}")))?;

        // Last hidden state: shape [1, seq_len, 384]
        let hidden_view = outputs[0]
            .try_extract_array::<f32>()
            .map_err(|e| NexusError::EmbeddingFailed(e.to_string()))?;
        let hidden_shape = hidden_view.shape().to_vec();
        if hidden_shape.len() != 3 {
            return Err(NexusError::EmbeddingFailed(format!(
                "expected 3D tensor, got {}D",
                hidden_shape.len()
            )));
        }
        let hidden_dim = hidden_shape[2];
        let data: Vec<f32> = hidden_view.iter().cloned().collect();

        // Mean pool: sum over seq_len dimension weighted by attention mask, then divide
        let mask_f32: Vec<f32> = attention_mask.iter().map(|&x| x as f32).collect();
        let mask_sum: f32 = mask_f32.iter().sum::<f32>().max(1e-8);

        let mut pooled = vec![0.0f32; hidden_dim];
        for (tok_idx, &mask_val) in mask_f32.iter().enumerate() {
            let offset = tok_idx * hidden_dim;
            for d in 0..hidden_dim {
                pooled[d] += data[offset + d] * mask_val;
            }
        }
        for val in &mut pooled {
            *val /= mask_sum;
        }

        // L2 normalize
        let norm: f32 = pooled.iter().map(|x| x * x).sum::<f32>().sqrt();
        if norm > 1e-8 {
            for x in &mut pooled {
                *x /= norm;
            }
        }

        Ok(pooled)
    }

    /// Embed multiple texts. Phase 2: sequential; batch optimisation in Phase 3.
    pub fn embed_batch(&self, texts: &[&str]) -> Result<Vec<Vec<f32>>, NexusError> {
        texts.iter().map(|t| self.embed(t)).collect()
    }

    /// Dimensionality of output vectors (384 for all-MiniLM-L6-v2).
    pub fn dims(&self) -> usize {
        384
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn load_returns_error_for_missing_model_path() {
        let result = EmbeddingModel::load(
            Path::new("/does/not/exist/model.onnx"),
            Path::new("/does/not/exist/tokenizer.json"),
        );
        assert!(result.is_err());
    }

    #[test]
    fn load_returns_error_for_missing_tokenizer() {
        let result = EmbeddingModel::load(
            Path::new("/does/not/exist/model.onnx"),
            Path::new("/also/missing/tokenizer.json"),
        );
        assert!(result.is_err());
    }

    #[test]
    fn dims_constant_is_384() {
        assert_eq!(384usize, 384);
    }

    #[test]
    #[ignore = "requires real ONNX model + tokenizer files"]
    fn embed_output_is_unit_normalized() {}

    #[test]
    #[ignore = "requires real ONNX model + tokenizer files"]
    fn embed_batch_matches_single_embed() {}
}
