package com.nexusfiles.app.ui.kg

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface KgUiState {
    data object Loading : KgUiState
    data class Loaded(
        val entities: List<uniffi.nexus_core.KgEntity>,
        val edges: List<uniffi.nexus_core.KgEdge>,
        val entityCount: Int,
    ) : KgUiState
    data object Empty : KgUiState
    data class Error(val message: String) : KgUiState
}

@HiltViewModel
class KnowledgeGraphViewModel @Inject constructor(
    private val repository: NexusCoreRepository,
    private val prefsRepository: UserPreferencesRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<KgUiState>(KgUiState.Loading)
    val uiState: StateFlow<KgUiState> = _uiState.asStateFlow()

    /**
     * True once the user has dismissed the first-visit tutorial modal.
     * Persisted in DataStore so it only shows once across app restarts.
     */
    val tutorialSeen: StateFlow<Boolean> = prefsRepository.userPreferences
        .map { it.kgTutorialSeen }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    init { loadGraph() }

    fun loadGraph() {
        viewModelScope.launch {
            _uiState.value = KgUiState.Loading
            repository.getKnowledgeGraph()
                .onSuccess { data ->
                    _uiState.value = if (data.entities.isEmpty()) {
                        KgUiState.Empty
                    } else {
                        KgUiState.Loaded(
                            entities = data.entities,
                            edges = data.edges,
                            entityCount = data.entities.size,
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.value = KgUiState.Error(e.message ?: "Unknown error")
                }
        }
    }

    fun wipe() {
        viewModelScope.launch {
            repository.wipeKnowledgeGraph()
                .onSuccess { loadGraph() }
        }
    }

    /** Persist that the tutorial has been seen so it does not show again. */
    fun markTutorialSeen() {
        viewModelScope.launch {
            prefsRepository.setKgTutorialSeen(true)
        }
    }
}
