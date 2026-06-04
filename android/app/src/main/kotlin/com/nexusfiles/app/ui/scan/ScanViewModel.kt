package com.nexusfiles.app.ui.scan

import android.os.Environment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.ModelRepository
import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.ScanResultHolder
import com.nexusfiles.app.data.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data object Scanning : ScanUiState
    data class Done(val files: List<uniffi.nexus_core.ClassifiedFile>, val count: Int) : ScanUiState
    data class Error(val message: String) : ScanUiState
}

@HiltViewModel
class ScanViewModel @Inject constructor(
    private val repository: NexusCoreRepository,
    private val scanResultHolder: ScanResultHolder,
    private val modelRepository: ModelRepository,
    private val prefsRepository: UserPreferencesRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    /**
     * Start scanning [root]. Transitions: Idle -> Scanning -> Done or Error.
     * Defaults to external storage; tests can pass a fake path.
     */
    fun startScan(root: String = Environment.getExternalStorageDirectory().absolutePath) {
        if (_uiState.value is ScanUiState.Scanning) return
        viewModelScope.launch {
            _uiState.value = ScanUiState.Scanning
            repository.scanAndClassify(root)
                .onSuccess { files ->
                    scanResultHolder.files = files
                    prefsRepository.setLastScanTimestampMs(System.currentTimeMillis())
                    _uiState.value = ScanUiState.Done(files, files.size)
                    // Kick off background embedding index if the model is ready.
                    // Does not block navigation — fires-and-forgets.
                    if (modelRepository.isEmbeddingsReady()) {
                        viewModelScope.launch {
                            repository.embedAndIndex(files)
                            // Result is intentionally ignored; indexing is best-effort.
                        }
                    }
                }
                .onFailure { error ->
                    _uiState.value = ScanUiState.Error(error.message ?: "Unknown error")
                }
        }
    }
}
