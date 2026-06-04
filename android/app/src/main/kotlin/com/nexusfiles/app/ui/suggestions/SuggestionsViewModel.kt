package com.nexusfiles.app.ui.suggestions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.ErrorMapper
import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.ScanResultHolder
import com.nexusfiles.app.data.ScanScope
import com.nexusfiles.app.data.StoragePermissionHelper
import com.nexusfiles.app.data.includes
import com.nexusfiles.app.data.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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
    /**
     * No suggestions to show. [scopeFilteredAll] = true means the user has
     * scope filters that eliminated otherwise-available suggestions — drives a
     * "broaden your scope in Settings" empty state.
     */
    data class Empty(val scopeFilteredAll: Boolean = false) : SuggestionsUiState
    data class Error(val message: String) : SuggestionsUiState
}

@HiltViewModel
class SuggestionsViewModel @Inject constructor(
    private val repository: NexusCoreRepository,
    private val scanResultHolder: ScanResultHolder,
    private val prefsRepository: UserPreferencesRepository,
    private val storagePermissionHelper: StoragePermissionHelper,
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

    private val _permissionRequired = MutableStateFlow(!storagePermissionHelper.hasFullFileAccess())
    val permissionRequired: StateFlow<Boolean> = _permissionRequired.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    init {
        loadSuggestions()
    }

    /** Re-check the storage permission (called from UI when returning from Settings). */
    fun recheckPermission() {
        _permissionRequired.value = !storagePermissionHelper.hasFullFileAccess()
    }

    /** Dismiss the most recent batch-error snackbar. */
    fun clearLastError() {
        _lastError.value = null
    }

    /** Re-attempt loading suggestions after an error. */
    fun retry() {
        _uiState.value = SuggestionsUiState.Loading
        loadSuggestions()
    }

    private fun loadSuggestions() {
        viewModelScope.launch {
            val files = scanResultHolder.files
            val allSuggestions = repository.getSuggestions(files)

            // Apply the user's scan scope — only surface categories the user cares about.
            val scope = prefsRepository.userPreferences.first().scanScope
            val filtered = allSuggestions.filter { scope.includes(it.category) }

            // Group by category, then by confidence DESC within each group, so the
            // UI's sticky category headers find contiguous runs of items.
            val sorted = filtered.sortedWith(
                compareBy<uniffi.nexus_core.OrganizeSuggestion> { it.category.lowercase() }
                    .thenByDescending { it.confidence }
            )

            _uiState.value = if (sorted.isEmpty()) {
                // True empty if the underlying file scan yielded nothing.
                // Scope-empty if the scan had suggestions but the filter dropped them all.
                SuggestionsUiState.Empty(scopeFilteredAll = allSuggestions.isNotEmpty())
            } else {
                SuggestionsUiState.Loaded(
                    pending = sorted,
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
                .onSuccess {
                    updateLoaded { state ->
                        state.copy(approvedIds = state.approvedIds + suggestion.filePath)
                    }
                }
                .onFailure { error ->
                    _uiState.value = SuggestionsUiState.Error(ErrorMapper.toUserMessage(error))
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
            // Track which paths were actually processed in this batch so the
            // final state update only marks those as approved — concurrent
            // rejections are preserved.
            val processedPaths = mutableSetOf<String>()
            var firstError: Throwable? = null
            for (suggestion in state.pending) {
                if (suggestion.filePath in state.approvedIds ||
                    suggestion.filePath in state.rejectedIds
                ) continue
                repository.applySuggestion(suggestion)
                    .onSuccess { actionId ->
                        actionIds += actionId
                        processedPaths += suggestion.filePath
                    }
                    .onFailure { error ->
                        if (firstError == null) firstError = error
                    }
            }
            // Commit partial successes first…
            if (processedPaths.isNotEmpty()) {
                updateLoaded { current ->
                    current.copy(
                        approvedIds = current.approvedIds + processedPaths,
                        lastBatchActionIds = actionIds,
                    )
                }
            }
            // …then surface the first error, if any. Don't overwrite the whole
            // state — keep items visible; show a separate error flag instead.
            firstError?.let { error ->
                _lastError.value = ErrorMapper.toUserMessage(error)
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
