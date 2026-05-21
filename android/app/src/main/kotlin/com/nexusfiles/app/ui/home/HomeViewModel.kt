package com.nexusfiles.app.ui.home

import android.os.Environment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.di.MainDispatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface HomeUiState {
    data object Idle : HomeUiState
    data object Loading : HomeUiState
    data class Success(val files: List<uniffi.nexus_core.ClassifiedFile>) : HomeUiState
    data class Error(val message: String) : HomeUiState
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: NexusCoreRepository,
    // Tests inject a TestDispatcher here to control coroutine execution.
    @MainDispatcher private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main,
) : ViewModel() {

    private val _uiState = MutableStateFlow<HomeUiState>(HomeUiState.Idle)
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    /**
     * Kicks off a file scan rooted at [root] (defaults to external storage).
     * Runs entirely on [Dispatchers.IO] inside the repository — never blocks
     * the main thread. Updates [uiState] with Loading → Success or Error.
     *
     * @param root Absolute path to scan. Defaults to
     *   [Environment.getExternalStorageDirectory]. Tests can pass a fake path.
     */
    fun scan(root: String = Environment.getExternalStorageDirectory().absolutePath) {
        viewModelScope.launch(mainDispatcher) {
            _uiState.value = HomeUiState.Loading
            repository.scanAndClassify(root)
                .onSuccess { files ->
                    _uiState.value = HomeUiState.Success(files)
                }
                .onFailure { error ->
                    _uiState.value = HomeUiState.Error(error.message ?: "Unknown error")
                }
        }
    }
}
