use std::path::Path;

use crate::{Classification, NexusError, ScannedFile};

pub trait ProgressSink: Send {
    fn on_progress(&self, scanned: usize, total_estimate: usize);
}

pub trait FileScanner: Send + Sync {
    fn scan(
        &self,
        root: &Path,
        progress: &dyn ProgressSink,
    ) -> Result<Vec<ScannedFile>, NexusError>;
}

pub trait FileClassifier: Send + Sync {
    fn classify(&self, file: &ScannedFile) -> Classification;
}
