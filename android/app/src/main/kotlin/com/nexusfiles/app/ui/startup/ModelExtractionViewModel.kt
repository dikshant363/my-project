package com.nexusfiles.app.ui.startup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.ModelRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ModelExtractionState {
    data object Idle : ModelExtractionState
    data object AlreadyExtracted : ModelExtractionState
    data class Extracting(val currentFile: String, val fraction: Float) : ModelExtractionState
    data object Done : ModelExtractionState
}

@HiltViewModel
class ModelExtractionViewModel @Inject constructor(
    private val modelRepository: ModelRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<ModelExtractionState>(ModelExtractionState.Idle)
    val state: StateFlow<ModelExtractionState> = _state.asStateFlow()

    init {
        checkAndExtract()
    }

    private fun checkAndExtract() {
        viewModelScope.launch {
            if (modelRepository.areAllBundledModelsExtracted()) {
                _state.value = ModelExtractionState.Done
                return@launch
            }

            modelRepository.extractBundledModels { filename, done, total ->
                val fraction = if (total > 0) done.toFloat() / total else 0f
                _state.value = ModelExtractionState.Extracting(
                    currentFile = filename,
                    fraction = fraction,
                )
            }

            _state.value = ModelExtractionState.Done
        }
    }
}
