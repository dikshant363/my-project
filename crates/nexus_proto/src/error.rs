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
    // OCR variants (Phase 4a)
    #[error("OCR model load failed: {0}")]
    OcrModelLoadFailed(String),
    #[error("OCR preprocessing failed: {0}")]
    OcrPreprocessFailed(String),
    #[error("OCR unsupported script")]
    OcrUnsupportedScript,
    #[error("OCR inference failed: {0}")]
    OcrInferenceFailed(String),
    // Vision variants (Phase 4a)
    #[error("vision model load failed: {0}")]
    VisionModelLoadFailed(String),
    #[error("vision inference failed: {0}")]
    VisionInferenceFailed(String),
    // Vault variants (Phase 4a)
    #[error("vault DB error: {0}")]
    VaultDbError(String),
    #[error("vault item not found: {0}")]
    VaultItemNotFound(String),
    #[error("vault authentication required")]
    VaultAuthenticationRequired,
    #[error("vault crypto failed: {0}")]
    VaultCryptoFailed(String),
    #[error("vault decryption failed")]
    VaultDecryptionFailed,
}
