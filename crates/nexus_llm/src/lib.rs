use nexus_proto::NexusError;
use std::path::{Path, PathBuf};
use std::sync::{Mutex, MutexGuard};
use std::time::Instant;

// ── Public types ─────────────────────────────────────────────────────────────

#[derive(Debug, Clone, serde::Serialize, serde::Deserialize)]
pub struct ChatMessage {
    pub role: String, // "system" | "user" | "assistant"
    pub content: String,
}

#[derive(Debug, Clone, serde::Serialize, serde::Deserialize)]
pub struct LlamaParams {
    pub n_ctx: u32,        // context window tokens
    pub n_gpu_layers: i32, // GPU layers to offload (0 = CPU only)
    pub temperature: f32,  // sampling temperature
    pub top_p: f32,        // nucleus sampling cutoff
    pub seed: u32,         // RNG seed
    pub max_tokens: u32,   // default generation limit
}

impl Default for LlamaParams {
    fn default() -> Self {
        Self {
            n_ctx: 2048,
            n_gpu_layers: 0,
            temperature: 0.7,
            top_p: 0.9,
            seed: 42,
            max_tokens: 512,
        }
    }
}

// ── Format helpers ────────────────────────────────────────────────────────────

/// Detect the chat format from the model filename.
pub fn detect_chat_format(model_path: &Path) -> ChatFormat {
    let name = model_path
        .file_name()
        .map(|n| n.to_string_lossy().to_lowercase())
        .unwrap_or_default();
    if name.contains("gemma") {
        ChatFormat::Gemma3
    } else {
        // Qwen2.5, Phi, ChatML-tagged models, and everything else: use ChatML
        ChatFormat::ChatML
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum ChatFormat {
    Gemma3,
    ChatML,
}

/// Format messages as the Gemma-3 chat template.
/// Exposed publicly so callers can inspect the formatted prompt.
pub fn format_gemma3_chat(messages: &[ChatMessage]) -> String {
    let mut prompt = String::new();
    for msg in messages {
        match msg.role.as_str() {
            "system" => {
                // Gemma-3 has no native system role — prepend content as a user turn.
                prompt.push_str(&format!(
                    "<start_of_turn>user\n{}<end_of_turn>\n",
                    msg.content
                ));
            }
            "user" => {
                prompt.push_str(&format!(
                    "<start_of_turn>user\n{}<end_of_turn>\n",
                    msg.content
                ));
            }
            "assistant" => {
                prompt.push_str(&format!(
                    "<start_of_turn>model\n{}<end_of_turn>\n",
                    msg.content
                ));
            }
            other => {
                log::warn!("nexus_llm: unknown role '{other}', skipping");
            }
        }
    }
    prompt.push_str("<start_of_turn>model\n");
    prompt
}

/// Format messages as ChatML — compatible with Qwen2.5, Phi-3.5, and many others.
pub fn format_chatml(messages: &[ChatMessage]) -> String {
    let mut prompt = String::new();
    for msg in messages {
        let role = match msg.role.as_str() {
            "assistant" => "assistant",
            "system" => "system",
            _ => "user",
        };
        prompt.push_str(&format!(
            "<|im_start|>{}\n{}<|im_end|>\n",
            role, msg.content
        ));
    }
    prompt.push_str("<|im_start|>assistant\n");
    prompt
}

/// Format messages using the detected format for the given model path.
pub fn format_chat(messages: &[ChatMessage], model_path: &Path) -> String {
    match detect_chat_format(model_path) {
        ChatFormat::Gemma3 => format_gemma3_chat(messages),
        ChatFormat::ChatML => format_chatml(messages),
    }
}

// ── LlamaSession ─────────────────────────────────────────────────────────────

/// A single loaded llama.cpp model session.
/// Creating one loads the GGUF file into RAM; drop it to unload.
pub struct LlamaSession {
    #[cfg(feature = "llm")]
    inner: LlamaSessionInner,
    #[cfg(not(feature = "llm"))]
    _marker: std::marker::PhantomData<()>,
    params: LlamaParams,
    pub model_path: PathBuf,
}

#[cfg(feature = "llm")]
struct LlamaSessionInner {
    backend: llama_cpp_2::llama_backend::LlamaBackend,
    model: llama_cpp_2::model::LlamaModel,
}

impl LlamaSession {
    /// Load a GGUF model file.
    ///
    /// Returns `Err(ModelNotLoaded)` immediately if the `llm` feature is disabled.
    pub fn load(model_path: &Path, params: LlamaParams) -> Result<Self, NexusError> {
        #[cfg(feature = "llm")]
        {
            if !model_path.exists() {
                return Err(NexusError::ModelNotLoaded(format!(
                    "model file not found: {}",
                    model_path.display()
                )));
            }
            let backend = llama_cpp_2::llama_backend::LlamaBackend::init()
                .map_err(|e| NexusError::LlmError(format!("backend init: {e}")))?;
            let model_params = llama_cpp_2::model::params::LlamaModelParams::default();
            let model =
                llama_cpp_2::model::LlamaModel::load_from_file(&backend, model_path, &model_params)
                    .map_err(|e| NexusError::LlmError(format!("model load: {e}")))?;
            Ok(Self {
                inner: LlamaSessionInner { backend, model },
                params,
                model_path: model_path.to_path_buf(),
            })
        }
        #[cfg(not(feature = "llm"))]
        {
            let _ = model_path;
            Err(NexusError::ModelNotLoaded(
                "nexus_llm compiled without the 'llm' feature — cmake required".to_string(),
            ))
        }
    }

    /// Generate text continuing `prompt`, stopping at `stop` sequences or `max_tokens`.
    pub fn generate(
        &self,
        prompt: &str,
        max_tokens: u32,
        stop: &[&str],
    ) -> Result<String, NexusError> {
        #[cfg(feature = "llm")]
        {
            self.generate_inner(prompt, max_tokens, stop)
        }
        #[cfg(not(feature = "llm"))]
        {
            let _ = (prompt, max_tokens, stop);
            Err(NexusError::ModelNotLoaded(
                "llm feature disabled".to_string(),
            ))
        }
    }

    /// Generate a chat reply. Format and stop tokens are auto-detected from the model filename.
    pub fn chat(&self, messages: &[ChatMessage], max_tokens: u32) -> Result<String, NexusError> {
        let fmt = detect_chat_format(&self.model_path);
        let (prompt, stop_tokens): (String, &[&str]) = match fmt {
            ChatFormat::Gemma3 => (format_gemma3_chat(messages), &["<end_of_turn>", "<eos>"]),
            ChatFormat::ChatML => (format_chatml(messages), &["<|im_end|>", "<|endoftext|>"]),
        };
        self.generate(&prompt, max_tokens, stop_tokens)
    }

    #[cfg(feature = "llm")]
    fn generate_inner(
        &self,
        prompt: &str,
        max_tokens: u32,
        stop: &[&str],
    ) -> Result<String, NexusError> {
        use llama_cpp_2::context::params::LlamaContextParams;
        use llama_cpp_2::llama_batch::LlamaBatch;
        use llama_cpp_2::sampling::LlamaSampler;

        let ctx_params =
            LlamaContextParams::default().with_n_ctx(std::num::NonZeroU32::new(self.params.n_ctx));

        let mut ctx = self
            .inner
            .model
            .new_context(&self.inner.backend, ctx_params)
            .map_err(|e| NexusError::LlmError(format!("context: {e}")))?;

        // Tokenise the prompt
        let tokens = self
            .inner
            .model
            .str_to_token(prompt, llama_cpp_2::model::AddBos::Always)
            .map_err(|e| NexusError::LlmError(format!("tokenize: {e}")))?;

        let n_tokens = tokens.len();
        let mut batch = LlamaBatch::new(n_tokens.max(512), 1);
        for (i, &tok) in tokens.iter().enumerate() {
            batch
                .add(tok, i as i32, &[0], i == n_tokens - 1)
                .map_err(|e| NexusError::LlmError(format!("batch add: {e}")))?;
        }
        ctx.decode(&mut batch)
            .map_err(|e| NexusError::LlmError(format!("decode: {e}")))?;

        // Sampler chain: temperature → top-p → distribution
        let mut sampler = LlamaSampler::chain_simple([
            LlamaSampler::temp(self.params.temperature),
            LlamaSampler::top_p(self.params.top_p, 1),
            LlamaSampler::dist(self.params.seed),
        ]);

        let mut output = String::new();
        let mut decoder = encoding_rs::UTF_8.new_decoder();

        for n_pos in n_tokens as i32..(n_tokens as i32 + max_tokens as i32) {
            let token = sampler.sample(&ctx, batch.n_tokens() - 1);
            sampler.accept(token);

            if token == self.inner.model.token_eos() {
                break;
            }

            let piece = self
                .inner
                .model
                .token_to_piece(token, &mut decoder, true, None)
                .map_err(|e| NexusError::LlmError(format!("token decode: {e}")))?;

            output.push_str(&piece);

            // Check stop sequences
            if stop.iter().any(|s| output.contains(s)) {
                for s in stop {
                    if let Some(pos) = output.find(s) {
                        output.truncate(pos);
                    }
                }
                break;
            }

            batch.clear();
            batch
                .add(token, n_pos, &[0], true)
                .map_err(|e| NexusError::LlmError(format!("batch add: {e}")))?;
            ctx.decode(&mut batch)
                .map_err(|e| NexusError::LlmError(format!("decode: {e}")))?;
        }

        Ok(output.trim().to_string())
    }
}

// ── LlamaModelManager ─────────────────────────────────────────────────────────

/// Thread-safe wrapper that keeps at most one `LlamaSession` loaded.
/// Automatically unloads the model after a configurable idle period.
pub struct LlamaModelManager {
    model_path: PathBuf,
    params: LlamaParams,
    session: Mutex<Option<LlamaSession>>,
    last_used: Mutex<Instant>,
}

impl LlamaModelManager {
    pub fn new(model_path: PathBuf, params: LlamaParams) -> Self {
        Self {
            model_path,
            params,
            session: Mutex::new(None),
            last_used: Mutex::new(Instant::now()),
        }
    }

    pub fn is_loaded(&self) -> bool {
        self.session.lock().map(|g| g.is_some()).unwrap_or(false)
    }

    fn lock_session(&self) -> Result<MutexGuard<'_, Option<LlamaSession>>, NexusError> {
        self.session
            .lock()
            .map_err(|_| NexusError::LlmError("session mutex poisoned".to_string()))
    }

    fn ensure_loaded(&self) -> Result<(), NexusError> {
        let mut guard = self.lock_session()?;
        if guard.is_none() {
            log::info!("Loading LLM from {}", self.model_path.display());
            *guard = Some(LlamaSession::load(&self.model_path, self.params.clone())?);
        }
        *self
            .last_used
            .lock()
            .map_err(|_| NexusError::LlmError("last_used mutex poisoned".to_string()))? =
            Instant::now();
        Ok(())
    }

    pub fn generate(
        &self,
        prompt: &str,
        max_tokens: u32,
        stop: &[&str],
    ) -> Result<String, NexusError> {
        self.ensure_loaded()?;
        let guard = self.lock_session()?;
        // SAFETY: ensure_loaded just set Some(_) and we hold the lock.
        guard.as_ref().unwrap().generate(prompt, max_tokens, stop)
    }

    pub fn chat(&self, messages: &[ChatMessage], max_tokens: u32) -> Result<String, NexusError> {
        self.ensure_loaded()?;
        let guard = self.lock_session()?;
        guard.as_ref().unwrap().chat(messages, max_tokens)
    }

    /// Unload the model if it has been idle for at least `idle_secs` seconds.
    pub fn unload_if_idle(&self, idle_secs: u64) {
        let idle = {
            match self.last_used.lock() {
                Ok(g) => g.elapsed().as_secs(),
                Err(_) => return,
            }
        };
        if idle >= idle_secs && self.is_loaded() {
            log::info!("Unloading LLM after {idle}s idle");
            if let Ok(mut guard) = self.session.lock() {
                *guard = None;
            }
        }
    }
}

// ── Tests ─────────────────────────────────────────────────────────────────────

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn load_returns_error_for_missing_model() {
        let result = LlamaSession::load(Path::new("/no/such/model.gguf"), LlamaParams::default());
        assert!(result.is_err(), "should error for missing model, got Ok");
    }

    #[test]
    fn manager_starts_unloaded() {
        let mgr =
            LlamaModelManager::new(PathBuf::from("/nonexistent.gguf"), LlamaParams::default());
        assert!(!mgr.is_loaded());
    }

    #[test]
    fn manager_generate_errors_for_missing_model() {
        let mgr =
            LlamaModelManager::new(PathBuf::from("/nonexistent.gguf"), LlamaParams::default());
        let result = mgr.generate("hello", 10, &[]);
        assert!(result.is_err());
    }

    #[test]
    fn chat_message_serde_round_trip() {
        let msg = ChatMessage {
            role: "user".to_string(),
            content: "Hello, world!".to_string(),
        };
        let json = serde_json::to_string(&msg).unwrap();
        let back: ChatMessage = serde_json::from_str(&json).unwrap();
        assert_eq!(back.role, msg.role);
        assert_eq!(back.content, msg.content);
    }

    #[test]
    fn gemma_chat_template_user_turn() {
        let msgs = vec![ChatMessage {
            role: "user".to_string(),
            content: "What files do I have?".to_string(),
        }];
        let prompt = format_gemma3_chat(&msgs);
        assert!(prompt.contains("<start_of_turn>user"));
        assert!(prompt.contains("What files do I have?"));
        assert!(prompt.contains("<end_of_turn>"));
        assert!(prompt.ends_with("<start_of_turn>model\n"));
    }

    #[test]
    fn gemma_chat_template_multi_turn() {
        let msgs = vec![
            ChatMessage {
                role: "user".to_string(),
                content: "Question".to_string(),
            },
            ChatMessage {
                role: "assistant".to_string(),
                content: "Answer".to_string(),
            },
            ChatMessage {
                role: "user".to_string(),
                content: "Follow-up".to_string(),
            },
        ];
        let prompt = format_gemma3_chat(&msgs);
        assert!(prompt.contains("<start_of_turn>model\nAnswer"));
        assert!(prompt.ends_with("<start_of_turn>model\n"));
    }

    #[test]
    fn unload_if_idle_no_panic_when_never_loaded() {
        let mgr = LlamaModelManager::new(PathBuf::from("/fake.gguf"), LlamaParams::default());
        mgr.unload_if_idle(0); // Should not panic
        assert!(!mgr.is_loaded());
    }

    #[test]
    #[ignore = "requires a real GGUF model file (~800 MB)"]
    fn generate_produces_nonempty_output() {}
}
