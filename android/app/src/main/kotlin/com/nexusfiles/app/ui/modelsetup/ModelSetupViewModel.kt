package com.nexusfiles.app.ui.modelsetup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.DownloadProgress
import com.nexusfiles.app.data.ModelEntry
import com.nexusfiles.app.data.ModelManifest
import com.nexusfiles.app.data.ModelRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ModelUiEntry(
    val entry: ModelEntry,
    val isPresent: Boolean,
    val downloadId: Long? = null,
    val progress: DownloadProgress? = null,
)

sealed interface ModelSetupUiState {
    data object Loading : ModelSetupUiState
    data class Ready(
        val models: List<ModelUiEntry>,
        val canContinue: Boolean,
    ) : ModelSetupUiState
    data class Error(val message: String) : ModelSetupUiState
}

@HiltViewModel
class ModelSetupViewModel @Inject constructor(
    private val repository: ModelRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<ModelSetupUiState>(ModelSetupUiState.Loading)
    val uiState: StateFlow<ModelSetupUiState> = _uiState.asStateFlow()

    private val activeDownloads = mutableMapOf<String, Long>() // modelId -> downloadId

    init { loadManifest() }

    private fun loadManifest() {
        viewModelScope.launch {
            runCatching { repository.loadManifest() }
                .onSuccess { manifest -> updateState(manifest) }
                .onFailure { e -> _uiState.value = ModelSetupUiState.Error(e.message ?: "Failed to load manifest") }
        }
    }

    private fun updateState(manifest: ModelManifest) {
        val entries = manifest.models.map { entry ->
            ModelUiEntry(
                entry = entry,
                isPresent = repository.isModelPresent(entry.filename),
                downloadId = activeDownloads[entry.id],
                progress = activeDownloads[entry.id]?.let { repository.queryProgress(it) },
            )
        }
        _uiState.value = ModelSetupUiState.Ready(
            models = entries,
            canContinue = repository.isEmbeddingsReady(),
        )
    }

    fun startDownload(entry: ModelEntry) {
        viewModelScope.launch {
            val downloadId = repository.startDownload(entry)
            activeDownloads[entry.id] = downloadId
            // Poll progress every 500 ms until the download completes or fails
            while (true) {
                delay(500)
                val progress = repository.queryProgress(downloadId) ?: break
                if (progress.isComplete) {
                    val uri = progress.localUri
                    if (uri != null) {
                        repository.verifyAndInstall(uri, entry)
                    }
                    activeDownloads.remove(entry.id)
                    loadManifest()
                    break
                }
                if (progress.isFailed) {
                    activeDownloads.remove(entry.id)
                    loadManifest()
                    break
                }
                loadManifest() // refresh progress display
            }
        }
    }
}
