use thiserror::Error;

#[derive(Debug, Error)]
pub enum NexusError {
    #[error("I/O error: {0}")]
    Io(#[from] std::io::Error),
    #[error("scan failed: {0}")]
    ScanFailed(String),
    #[error("classify failed: {0}")]
    ClassifyFailed(String),
    #[error("FFI panic: {0}")]
    FfiPanic(String),
    #[error("UTF-8 error: {0}")]
    Utf8(#[from] std::str::Utf8Error),
    #[error("history DB error: {0}")]
    HistoryDbError(String),
    #[error("action not found: {0}")]
    ActionNotFound(String),
    #[error("undo failed: {0}")]
    UndoFailed(String),
    #[error("model not loaded: {0}")]
    ModelNotLoaded(String),
    #[error("embedding failed: {0}")]
    EmbeddingFailed(String),
    #[error("LLM error: {0}")]
    LlmError(String),
}
