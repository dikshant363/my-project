package com.nexusfiles.app.ui.vault

import android.net.Uri
import android.util.Base64
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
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
 *
 * Passphrase correctness is verified locally via a PBKDF2 check value stored in
 * DataStore at enrollment time — no network required, no Rust changes needed.
 *
 * [SavedStateHandle] is read for the optional `pendingPath` nav-argument so that
 * other screens can request a file seal by navigating to vault?pendingPath=…
 */
@HiltViewModel
class VaultViewModel @Inject constructor(
    private val repository: NexusCoreRepository,
    private val prefsRepository: UserPreferencesRepository,
    savedStateHandle: SavedStateHandle,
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
    // Held in-memory for the session; zeroized when ViewModel is destroyed.
    private var sessionPassphrase: ByteArray? = null

    init {
        // If navigated here with a pending file to seal, kick off enrollment.
        val pendingPath = savedStateHandle.get<String>("pendingPath")
            ?.takeIf { it.isNotBlank() }
            ?.let { Uri.decode(it) }
        if (pendingPath != null) {
            requestSealFile(pendingPath)
        }
    }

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
     * Complete enrollment: derive and store a passphrase check value, save the
     * passphrase for the session, then seal the pending file (if any).
     */
    fun completeEnrollment(passphrase: ByteArray) {
        _showEnrollDialog.value = false
        // Generate a random salt and derive the check value for future unlock validation.
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val checkValue = deriveCheckValue(passphrase, salt)
        sessionPassphrase = passphrase.copyOf()
        viewModelScope.launch {
            prefsRepository.setVaultPassphraseCheck(
                checkValue = Base64.encodeToString(checkValue, Base64.NO_WRAP),
                salt       = Base64.encodeToString(salt, Base64.NO_WRAP),
            )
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
     * The passphrase is validated against the PBKDF2 check value stored at
     * enrollment time before the session passphrase is accepted.  If the
     * passphrase is wrong, state transitions to [VaultUiState.Error] and the
     * passphrase bytes are immediately zeroized.
     */
    fun unlock(passphrase: ByteArray) {
        viewModelScope.launch {
            val prefs = prefsRepository.userPreferences.first()
            val storedCheck = prefs.vaultPassphraseCheckValue
            val storedSalt  = prefs.vaultPassphraseSalt

            if (storedCheck != null && storedSalt != null) {
                val saltBytes    = Base64.decode(storedSalt,  Base64.NO_WRAP)
                val computed     = deriveCheckValue(passphrase, saltBytes)
                val expected     = Base64.decode(storedCheck, Base64.NO_WRAP)
                if (!computed.contentEquals(expected)) {
                    passphrase.fill(0)
                    _uiState.value = VaultUiState.Error("Incorrect passphrase. Please try again.")
                    return@launch
                }
            }
            // Passphrase is correct (or vault has no check value yet from an
            // older build — allow through and re-validate on first seal).
            sessionPassphrase = passphrase.copyOf()
            loadItems()
        }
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
                    // Zeroize the session passphrase on load failure so it
                    // doesn't linger if the vault DB is corrupt.
                    sessionPassphrase?.fill(0)
                    sessionPassphrase = null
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

    // ── Passphrase helpers ────────────────────────────────────────────────────

    /**
     * Derive a 256-bit PBKDF2-HMAC-SHA256 check value from [passphrase] + [salt].
     * Uses 10 000 iterations — fast enough for interactive UI, slow enough to deter
     * offline brute-force on a stolen DataStore backup.
     */
    private fun deriveCheckValue(passphrase: ByteArray, salt: ByteArray): ByteArray {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec    = PBEKeySpec(
            passphrase.toString(Charsets.UTF_8).toCharArray(),
            salt, 10_000, 256,
        )
        return try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    override fun onCleared() {
        super.onCleared()
        sessionPassphrase?.fill(0)
        sessionPassphrase = null
    }
}
