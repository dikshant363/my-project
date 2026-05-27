package com.nexusfiles.app.ui.kg

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.NexusCoreRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
) : ViewModel() {

    private val _uiState = MutableStateFlow<KgUiState>(KgUiState.Loading)
    val uiState: StateFlow<KgUiState> = _uiState.asStateFlow()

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
}
