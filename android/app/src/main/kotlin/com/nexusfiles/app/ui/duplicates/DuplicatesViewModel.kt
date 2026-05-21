package com.nexusfiles.app.ui.duplicates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.ScanResultHolder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface DuplicatesUiState {
    data object Loading : DuplicatesUiState
    data class Loaded(
        val groups: List<uniffi.nexus_core.DuplicateGroup>,
        val recoverableBytes: Long,
    ) : DuplicatesUiState
    data object Empty : DuplicatesUiState
    data class Error(val message: String) : DuplicatesUiState
}

@HiltViewModel
class DuplicatesViewModel @Inject constructor(
    private val repository: NexusCoreRepository,
    private val scanResultHolder: ScanResultHolder,
) : ViewModel() {

    private val _uiState = MutableStateFlow<DuplicatesUiState>(DuplicatesUiState.Loading)
    val uiState: StateFlow<DuplicatesUiState> = _uiState.asStateFlow()

    /** Live reference to the classified file list for size lookups. */
    private var allFiles: List<uniffi.nexus_core.ClassifiedFile> = emptyList()

    init {
        loadDuplicates()
    }

    private fun loadDuplicates() {
        viewModelScope.launch {
            allFiles = scanResultHolder.files
            repository.findDuplicates(allFiles)
                .onSuccess { groups ->
                    if (groups.isEmpty()) {
                        _uiState.value = DuplicatesUiState.Empty
                    } else {
                        // Recoverable = sum of non-first-file sizes per group.
                        val recoverable = groups.sumOf { group ->
                            group.filePaths.drop(1).sumOf { path ->
                                allFiles.find { it.path == path }?.sizeBytes?.toLong() ?: 0L
                            }
                        }
                        _uiState.value = DuplicatesUiState.Loaded(groups, recoverable)
                    }
                }
                .onFailure { error ->
                    _uiState.value = DuplicatesUiState.Error(error.message ?: "Unknown error")
                }
        }
    }

    /** Trash a single file and remove it from the displayed groups. */
    fun trashFile(path: String) {
        viewModelScope.launch {
            repository.trashFile(path)
                .onSuccess {
                    removePathFromGroups(path)
                }
        }
    }

    /**
     * Keep the first file in [group] and trash all others ("best" = first entry).
     * Groups that end up with fewer than 2 paths are removed from the list.
     */
    fun keepBest(group: uniffi.nexus_core.DuplicateGroup) {
        val toTrash = group.filePaths.drop(1)
        for (path in toTrash) {
            trashFile(path)
        }
    }

    private fun removePathFromGroups(path: String) {
        val loaded = _uiState.value as? DuplicatesUiState.Loaded ?: return
        val updatedGroups = loaded.groups
            .map { group ->
                uniffi.nexus_core.DuplicateGroup(
                    filePaths = group.filePaths.filter { it != path },
                    duplicateType = group.duplicateType,
                    confidence = group.confidence,
                )
            }
            .filter { it.filePaths.size >= 2 }

        if (updatedGroups.isEmpty()) {
            _uiState.value = DuplicatesUiState.Empty
        } else {
            val recoverable = updatedGroups.sumOf { group ->
                group.filePaths.drop(1).sumOf { p ->
                    allFiles.find { it.path == p }?.sizeBytes?.toLong() ?: 0L
                }
            }
            _uiState.value = DuplicatesUiState.Loaded(updatedGroups, recoverable)
        }
    }
}
