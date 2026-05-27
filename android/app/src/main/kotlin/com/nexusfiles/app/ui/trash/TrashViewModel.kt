package com.nexusfiles.app.ui.trash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.NexusCoreRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

sealed interface TrashUiState {
    data object Loading : TrashUiState
    data object Empty : TrashUiState
    data class Loaded(
        val items: List<uniffi.nexus_core.HistoryEntry>,
        val totalCount: Int,
        /** True if the sorted/filtered list differs from [items]. */
        val isFiltered: Boolean,
    ) : TrashUiState
    data class Error(val message: String) : TrashUiState
}

@HiltViewModel
class TrashViewModel @Inject constructor(
    private val repository: NexusCoreRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<TrashUiState>(TrashUiState.Loading)
    val uiState: StateFlow<TrashUiState> = _uiState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    /** Sort modes: "newest", "oldest", "expiring_soon". */
    private val _sortMode = MutableStateFlow("newest")
    val sortMode: StateFlow<String> = _sortMode.asStateFlow()

    /** All trash items loaded from the repository. */
    private var allItems: List<uniffi.nexus_core.HistoryEntry> = emptyList()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = TrashUiState.Loading
            repository.getTrashItems()
                .onSuccess { items ->
                    allItems = items
                    applyFilter()
                }
                .onFailure { e ->
                    _uiState.value = TrashUiState.Error(e.message ?: "Failed to load trash")
                }
        }
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
        applyFilter()
    }

    fun setSortMode(mode: String) {
        _sortMode.value = mode
        applyFilter()
    }

    /** Restore (undo) a trashed item back to its original location. */
    fun restore(actionId: String) {
        viewModelScope.launch {
            repository.undoAction(actionId)
                .onSuccess { refresh() }
                .onFailure { e ->
                    _uiState.value = TrashUiState.Error("Restore failed: ${e.message}")
                }
        }
    }

    /**
     * Permanently delete a single item from Trash.
     * The file is removed from disk; this cannot be undone.
     */
    fun permanentlyDelete(actionId: String) {
        viewModelScope.launch {
            repository.purgeFromTrash(actionId)
                .onSuccess { refresh() }
                .onFailure { e ->
                    _uiState.value = TrashUiState.Error("Delete failed: ${e.message}")
                }
        }
    }

    /**
     * Permanently delete ALL items currently in Trash.
     * Each file is removed from disk; this cannot be undone.
     */
    fun emptyTrash() {
        viewModelScope.launch {
            repository.emptyTrash()
                .onSuccess { refresh() }
                .onFailure { e ->
                    _uiState.value = TrashUiState.Error("Empty Trash failed: ${e.message}")
                }
        }
    }

    // ── Filtering / sorting ────────────────────────────────────────────────────

    private fun applyFilter() {
        val q = _searchQuery.value.lowercase()
        val filtered = allItems.filter { entry ->
            q.isBlank() || entry.srcPath.lowercase().contains(q)
        }
        val sorted = when (_sortMode.value) {
            "oldest"       -> filtered.sortedBy { it.timestampMs }
            "expiring_soon" -> filtered.sortedBy { it.timestampMs } // oldest first = soonest to expire
            else           -> filtered.sortedByDescending { it.timestampMs } // newest
        }
        _uiState.value = if (sorted.isEmpty()) {
            TrashUiState.Empty
        } else {
            TrashUiState.Loaded(
                items = sorted,
                totalCount = allItems.size,
                isFiltered = sorted.size != allItems.size,
            )
        }
    }
}
