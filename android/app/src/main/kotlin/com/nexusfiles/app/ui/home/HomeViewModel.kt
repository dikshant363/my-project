package com.nexusfiles.app.ui.home

import android.os.Environment
import android.os.StatFs
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.ScanResultHolder
import com.nexusfiles.app.data.UserPreferencesRepository
import com.nexusfiles.app.di.MainDispatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StorageStats(
    val usedBytes: Long,
    /** 0 if device total is unavailable (tests, restricted env). */
    val totalBytes: Long,
    val fileCount: Int,
    /** Bytes indexed per category key. */
    val usedByCategory: Map<String, Long>,
)

sealed interface HomeUiState {
    data object Idle : HomeUiState
    data object Loading : HomeUiState

    /** Previously this was `Success`; renamed to `HasData` in A2 (backward-compat shim below). */
    data class HasData(
        val files: List<uniffi.nexus_core.ClassifiedFile>,
        val stats: StorageStats,
        val trustStats: uniffi.nexus_core.TrustStats? = null,  // null until loaded
        /** Epoch ms of the last scan; 0L means "from cache, never directly observed". */
        val lastScanTimestampMs: Long = 0L,
    ) : HomeUiState

    data class Error(val message: String) : HomeUiState
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: NexusCoreRepository,
    private val scanResultHolder: ScanResultHolder,
    private val prefsRepository: UserPreferencesRepository,
    // Tests inject a TestDispatcher here to control coroutine execution.
    @MainDispatcher private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main,
) : ViewModel() {

    private val _uiState = MutableStateFlow<HomeUiState>(HomeUiState.Idle)
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        // Observe ScanResultHolder so that results produced by ScanViewModel
        // are reflected here without requiring HomeViewModel.scan() to be called.
        viewModelScope.launch(mainDispatcher) {
            scanResultHolder.filesFlow.collectLatest { files ->
                if (files.isNotEmpty() && _uiState.value !is HomeUiState.HasData) {
                    val stats = computeStats(files)
                    val trustStats = repository.getTrustStats().getOrNull()
                    val lastScan = prefsRepository.userPreferences.first().lastScanTimestampMs
                    _uiState.value = HomeUiState.HasData(files, stats, trustStats, lastScan)
                }
            }
        }
    }

    /**
     * Kicks off a file scan rooted at [root] (defaults to external storage).
     * Runs entirely on [Dispatchers.IO] inside the repository — never blocks
     * the main thread. Updates [uiState] with Loading → HasData or Error.
     *
     * @param root Absolute path to scan. Defaults to
     *   [Environment.getExternalStorageDirectory]. Tests can pass a fake path.
     */
    fun scan(root: String = Environment.getExternalStorageDirectory().absolutePath) {
        viewModelScope.launch(mainDispatcher) {
            _uiState.value = HomeUiState.Loading
            repository.scanAndClassify(root)
                .onSuccess { files ->
                    // Persist for other screens.
                    scanResultHolder.files = files
                    val now = System.currentTimeMillis()
                    prefsRepository.setLastScanTimestampMs(now)
                    val stats = computeStats(files)
                    // Load trust stats in background; null on failure is fine.
                    val trustStats = repository.getTrustStats().getOrNull()
                    _uiState.value = HomeUiState.HasData(files, stats, trustStats, now)
                }
                .onFailure { error ->
                    _uiState.value = HomeUiState.Error(error.message ?: "Unknown error")
                }
        }
    }

    private fun computeStats(files: List<uniffi.nexus_core.ClassifiedFile>): StorageStats {
        val usedByCategory = mutableMapOf<String, Long>()
        var totalUsed = 0L
        for (file in files) {
            val bytes = file.sizeBytes.toLong()
            totalUsed += bytes
            usedByCategory[file.category] = (usedByCategory[file.category] ?: 0L) + bytes
        }
        // Read device storage totals from StatFs. Returns 0 if the path is unavailable
        // (emulator with no external storage, restricted test env) — the ring chart
        // handles 0 by rendering no arc, which is correct for that scenario.
        val deviceTotalBytes: Long = runCatching {
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            stat.blockCountLong * stat.blockSizeLong
        }.getOrDefault(0L)

        return StorageStats(
            usedBytes = totalUsed,
            totalBytes = deviceTotalBytes,
            fileCount = files.size,
            usedByCategory = usedByCategory,
        )
    }
}
