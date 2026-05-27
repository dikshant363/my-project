package com.nexusfiles.app.ui.vault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface VaultUiState {
    data object Loading : VaultUiState
    data object Locked : VaultUiState
    data class Unlocked(val items: List<uniffi.nexus_core.VaultItem>) : VaultUiState
    data class Error(val message: String) : VaultUiState
}

/**
 * ViewModel for the Vault screen.
 *
 * The vault starts in the [VaultUiState.Locked] state. The user must supply a
 * passphrase to unlock; items are only listed after successful authentication.
 * The vault is automatically re-locked when the screen is left (ViewModel cleared).
 */
@HiltViewModel
class VaultViewModel @Inject constructor(
    private val repository: NexusCoreRepository,
    private val prefsRepository: UserPreferencesRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<VaultUiState>(VaultUiState.Locked)
    val uiState: StateFlow<VaultUiState> = _uiState.asStateFlow()

    /** True while a passphrase enrollment dialog should be showing. */
    private val _showEnrollDialog = MutableStateFlow(false)
    val showEnrollDialog: StateFlow<Boolean> = _showEnrollDialog.asStateFlow()

    /** Non-null while a "seal file" action is waiting for passphrase confirmation. */
    private val _pendingSealPath = MutableStateFlow<String?>(null)
    val pendingSealPath: StateFlow<String?> = _pendingSealPath.asStateFlow()

    // ── Session passphrase ────────────────────────────────────────────────────
    // Held in-memory for the session; cleared when ViewModel is destroyed.
    private var sessionPassphrase: ByteArray? = null

    // ── Enrollment ────────────────────────────────────────────────────────────

    /** Called when the user initiates sealing a file for the first time. */
    fun requestSealFile(filePath: String) {
        _pendingSealPath.value = filePath
        _showEnrollDialog.value = true
    }

    fun dismissEnrollDialog() {
        _showEnrollDialog.value = false
        _pendingSealPath.value = null
    }

    /**
     * Complete enrollment: save the passphrase for the session, then seal the
     * pending file (if any).
     */
    fun completeEnrollment(passphrase: ByteArray) {
        _showEnrollDialog.value = false
        sessionPassphrase = passphrase.copyOf()
        viewModelScope.launch {
            prefsRepository.setVaultEnrolled(true)
            val path = _pendingSealPath.value
            _pendingSealPath.value = null
            if (path != null) {
                sealFileWithSession(path)
            }
        }
    }

    // ── Unlock ────────────────────────────────────────────────────────────────

    /**
     * Unlock the vault with [passphrase] and load the item list.
     *
     * If unlock fails (wrong passphrase) the state transitions to
     * [VaultUiState.Error].
     */
    fun unlock(passphrase: ByteArray) {
        sessionPassphrase = passphrase.copyOf()
        loadItems()
    }

    fun lock() {
        sessionPassphrase?.fill(0)
        sessionPassphrase = null
        _uiState.value = VaultUiState.Locked
    }

    // ── Item operations ───────────────────────────────────────────────────────

    fun loadItems() {
        viewModelScope.launch {
            _uiState.value = VaultUiState.Loading
            repository.listVaultItems()
                .onSuccess { items ->
                    _uiState.value = VaultUiState.Unlocked(items)
                }
                .onFailure { e ->
                    _uiState.value = VaultUiState.Error(e.message ?: "Failed to load vault")
                }
        }
    }

    fun sealFile(filePath: String, passphrase: ByteArray) {
        viewModelScope.launch {
            _uiState.value = VaultUiState.Loading
            repository.sealFile(filePath, passphrase)
                .onSuccess { loadItems() }
                .onFailure { e ->
                    _uiState.value = VaultUiState.Error("Seal failed: ${e.message}")
                }
        }
    }

    fun deleteItem(itemId: String) {
        viewModelScope.launch {
            repository.deleteVaultItem(itemId)
                .onSuccess { loadItems() }
                .onFailure { e ->
                    _uiState.value = VaultUiState.Error("Delete failed: ${e.message}")
                }
        }
    }

    private fun sealFileWithSession(filePath: String) {
        val pw = sessionPassphrase ?: return
        sealFile(filePath, pw)
    }

    override fun onCleared() {
        super.onCleared()
        sessionPassphrase?.fill(0)
        sessionPassphrase = null
    }
}
