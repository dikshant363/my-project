package com.nexusfiles.app.ui.suggestions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.ScanResultHolder
import com.nexusfiles.app.data.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface SuggestionsUiState {
    data object Loading : SuggestionsUiState
    data class Loaded(
        val pending: List<uniffi.nexus_core.OrganizeSuggestion>,
        val approvedIds: Set<String>,
        val rejectedIds: Set<String>,
        /** Action IDs from the most recent batch approve — used by "Undo Last Batch". */
        val lastBatchActionIds: List<String>,
    ) : SuggestionsUiState
    data object Empty : SuggestionsUiState
}

@HiltViewModel
class SuggestionsViewModel @Inject constructor(
    private val repository: NexusCoreRepository,
    private val scanResultHolder: ScanResultHolder,
    private val prefsRepository: UserPreferencesRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<SuggestionsUiState>(SuggestionsUiState.Loading)
    val uiState: StateFlow<SuggestionsUiState> = _uiState.asStateFlow()

    // Phase 3: expose trust level for UI
    val aiTrustLevel: StateFlow<Int> = prefsRepository.userPreferences
        .map { it.aiTrustLevel }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0,
        )

    init {
        loadSuggestions()
    }

    private fun loadSuggestions() {
        viewModelScope.launch {
            val files = scanResultHolder.files
            val suggestions = repository.getSuggestions(files)
            _uiState.value = if (suggestions.isEmpty()) {
                SuggestionsUiState.Empty
            } else {
                SuggestionsUiState.Loaded(
                    pending = suggestions,
                    approvedIds = emptySet(),
                    rejectedIds = emptySet(),
                    lastBatchActionIds = emptyList(),
                )
            }
        }
    }

    /** Approve a single suggestion by applying it via the repository. */
    fun approveSuggestion(suggestion: uniffi.nexus_core.OrganizeSuggestion) {
        viewModelScope.launch {
            repository.applySuggestion(suggestion)
                .onSuccess { actionId ->
                    updateLoaded { state ->
                        state.copy(approvedIds = state.approvedIds + suggestion.filePath)
                    }
                }
        }
    }

    /** Mark a suggestion as rejected (locally only — no filesystem change). */
    fun rejectSuggestion(suggestion: uniffi.nexus_core.OrganizeSuggestion) {
        updateLoaded { state ->
            state.copy(rejectedIds = state.rejectedIds + suggestion.filePath)
        }
    }

    /** Approve all pending suggestions in bulk, recording action IDs for undo. */
    fun approveAll() {
        viewModelScope.launch {
            val state = _uiState.value as? SuggestionsUiState.Loaded ?: return@launch
            val actionIds = mutableListOf<String>()
            for (suggestion in state.pending) {
                if (suggestion.filePath in state.approvedIds ||
                    suggestion.filePath in state.rejectedIds
                ) continue
                repository.applySuggestion(suggestion)
                    .onSuccess { actionId -> actionIds += actionId }
            }
            updateLoaded { current ->
                val newApproved = current.pending.map { it.filePath }.toSet()
                current.copy(
                    approvedIds = newApproved,
                    lastBatchActionIds = actionIds,
                )
            }
        }
    }

    /** Undo all actions from the last batch approve. */
    fun undoLastBatch() {
        viewModelScope.launch {
            val state = _uiState.value as? SuggestionsUiState.Loaded ?: return@launch
            for (actionId in state.lastBatchActionIds) {
                repository.undoAction(actionId)
            }
            updateLoaded { current ->
                current.copy(
                    approvedIds = emptySet(),
                    lastBatchActionIds = emptyList(),
                )
            }
        }
    }

    private inline fun updateLoaded(
        transform: (SuggestionsUiState.Loaded) -> SuggestionsUiState.Loaded,
    ) {
        val current = _uiState.value as? SuggestionsUiState.Loaded ?: return
        _uiState.value = transform(current)
    }
}
