package com.nexusfiles.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.NexusCoreRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface HistoryUiState {
    data object Loading : HistoryUiState
    data class Loaded(val entries: List<uniffi.nexus_core.HistoryEntry>) : HistoryUiState
    data object Empty : HistoryUiState
    data class Error(val message: String) : HistoryUiState
}

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val repository: NexusCoreRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<HistoryUiState>(HistoryUiState.Loading)
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    init {
        loadHistory()
    }

    private fun loadHistory() {
        viewModelScope.launch {
            repository.getHistory()
                .onSuccess { entries ->
                    _uiState.value = if (entries.isEmpty()) {
                        HistoryUiState.Empty
                    } else {
                        HistoryUiState.Loaded(entries.sortedByDescending { it.timestampMs })
                    }
                }
                .onFailure { error ->
                    _uiState.value = HistoryUiState.Error(error.message ?: "Unknown error")
                }
        }
    }

    /** Undo the action identified by [actionId] and refresh the list. */
    fun undoAction(actionId: String) {
        viewModelScope.launch {
            repository.undoAction(actionId)
                .onSuccess {
                    // Mark the entry as undone in the local state immediately for responsiveness.
                    val loaded = _uiState.value as? HistoryUiState.Loaded ?: return@onSuccess
                    _uiState.value = HistoryUiState.Loaded(
                        loaded.entries.map { entry ->
                            if (entry.actionId == actionId) {
                                uniffi.nexus_core.HistoryEntry(
                                    actionId = entry.actionId,
                                    actionType = entry.actionType,
                                    srcPath = entry.srcPath,
                                    dstPath = entry.dstPath,
                                    timestampMs = entry.timestampMs,
                                    undone = true,
                                )
                            } else {
                                entry
                            }
                        },
                    )
                }
        }
    }
}
