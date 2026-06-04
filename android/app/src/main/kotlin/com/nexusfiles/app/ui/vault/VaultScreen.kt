package com.nexusfiles.app.ui.vault

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nexusfiles.app.ui.common.CardTone
import com.nexusfiles.app.ui.common.EmptyState
import com.nexusfiles.app.ui.common.NexusCard
import com.nexusfiles.app.ui.theme.ConfidenceHigh
import com.nexusfiles.app.ui.theme.ConfidenceMedium
import com.nexusfiles.app.ui.theme.NexusIndigo
import com.nexusfiles.app.ui.theme.Spacing
import com.nexusfiles.app.ui.theme.motionGentle

/**
 * Vault screen — shows opaque locked tiles (not blurred thumbnails — decision #9)
 * so no content shape/color leaks through.
 *
 * States:
 *  - [VaultUiState.Locked] → passphrase prompt
 *  - [VaultUiState.Loading] → spinner
 *  - [VaultUiState.Unlocked] → item list
 *  - [VaultUiState.Error] → inline error message
 *
 * Enrollment is triggered on first "Add to Vault" call via [VaultViewModel.requestSealFile].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    onBack: () -> Unit = {},
    viewModel: VaultViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val showEnroll by viewModel.showEnrollDialog.collectAsState()

    // Enrollment dialog — shown once when the user first seals a file.
    if (showEnroll) {
        EnrollmentDialog(
            onEnroll = { passphrase ->
                viewModel.completeEnrollment(passphrase.toByteArray())
            },
            onDismiss = { viewModel.dismissEnrollDialog() },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Secure Vault") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.semantics { contentDescription = "Go back" },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    val isUnlocked = uiState is VaultUiState.Unlocked
                    IconButton(
                        onClick = { if (isUnlocked) viewModel.lock() },
                        enabled = isUnlocked,
                        modifier = Modifier.semantics {
                            contentDescription = if (isUnlocked) "Lock vault" else "Vault locked"
                        },
                    ) {
                        Icon(
                            imageVector = if (isUnlocked) Icons.Default.LockOpen else Icons.Default.Lock,
                            contentDescription = null,
                        )
                    }
                },
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // Status banner (decision #10) — always visible below TopAppBar
            VaultStatusBanner(uiState = uiState)

            // Crossfade between Locked / Unlocked / Loading / Error so the
            // lock-to-unlock transition feels intentional rather than abrupt.
            val crossfadeSpec = motionGentle<Float>()
            AnimatedContent(
                targetState    = uiState,
                transitionSpec = { fadeIn(crossfadeSpec) togetherWith fadeOut(crossfadeSpec) },
                label          = "vaultState",
                contentKey     = { it::class },
                modifier       = Modifier.fillMaxSize(),
            ) { state ->
                Box(
                    modifier         = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    when (state) {
                        is VaultUiState.Loading -> CircularProgressIndicator(
                            modifier = Modifier.semantics { contentDescription = "Loading vault" }
                        )

                        is VaultUiState.Locked -> UnlockPanel(
                            onUnlock = { passphrase ->
                                viewModel.unlock(passphrase.toByteArray())
                            }
                        )

                        is VaultUiState.Unlocked -> {
                            if (state.items.isEmpty()) {
                                EmptyVaultMessage()
                            } else {
                                VaultItemList(
                                    items    = state.items,
                                    onDelete = { id -> viewModel.deleteItem(id) },
                                )
                            }
                        }

                        is VaultUiState.Error -> VaultErrorState(
                            message  = state.message,
                            onRetry  = { viewModel.lock() },
                        )
                    }
                }
            }
        }
    }
}

// ── Status banner ──────────────────────────────────────────────────────────────

@Composable
private fun VaultStatusBanner(uiState: VaultUiState) {
    val (label, containerColor) = when (uiState) {
        is VaultUiState.Unlocked -> "Session unlocked" to MaterialTheme.colorScheme.primaryContainer
        is VaultUiState.Locked   -> "Vault locked — files protected" to MaterialTheme.colorScheme.surfaceVariant
        is VaultUiState.Loading  -> "Loading…" to MaterialTheme.colorScheme.surfaceVariant
        is VaultUiState.Error    -> "Error" to MaterialTheme.colorScheme.errorContainer
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = label },
        color = containerColor,
    ) {
        Row(
            modifier              = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Icon(
                imageVector = if (uiState is VaultUiState.Unlocked) Icons.Default.LockOpen else Icons.Default.Lock,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

// ── Unlock panel ───────────────────────────────────────────────────────────────

@Composable
private fun UnlockPanel(onUnlock: (String) -> Unit) {
    var passphrase by remember { mutableStateOf("") }

    Column(
        modifier              = Modifier
            .fillMaxWidth()
            .padding(Spacing.xl),
        horizontalAlignment   = Alignment.CenterHorizontally,
        verticalArrangement   = Arrangement.spacedBy(Spacing.lg),
    ) {
        Icon(
            imageVector        = Icons.Default.Lock,
            contentDescription = null,
            modifier           = Modifier.size(64.dp),
            tint               = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = "Enter passphrase to unlock",
            style = MaterialTheme.typography.titleMedium,
        )
        OutlinedTextField(
            value = passphrase,
            onValueChange = { passphrase = it },
            label = { Text("Passphrase") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Passphrase input" },
        )
        FilledTonalButton(
            onClick = { onUnlock(passphrase) },
            enabled = passphrase.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Unlock vault" },
        ) {
            Text("Unlock")
        }
    }
}

// ── Empty state ────────────────────────────────────────────────────────────────

@Composable
private fun EmptyVaultMessage() {
    EmptyState(
        title        = "No files in vault",
        body         = "Long-press any file and choose \"Add to Vault\" to protect it.",
        illustration = {
            Box(
                modifier         = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(NexusIndigo.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector        = Icons.Default.Lock,
                    contentDescription = null,
                    modifier           = Modifier.size(32.dp),
                    tint               = NexusIndigo,
                )
            }
        },
    )
}

/**
 * Vault Error state — replaces the inline column-of-text the screen used
 * pre-E6 so that error UX shares the same illustrated-empty visual contract
 * as Suggestions/Home/Trash.
 */
@Composable
private fun VaultErrorState(message: String, onRetry: () -> Unit) {
    EmptyState(
        title        = "Vault error",
        body         = message,
        illustration = {
            Box(
                modifier         = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector        = Icons.Filled.Warning,
                    contentDescription = null,
                    modifier           = Modifier.size(32.dp),
                    tint               = MaterialTheme.colorScheme.error,
                )
            }
        },
        action = {
            FilledTonalButton(
                onClick  = onRetry,
                modifier = Modifier.semantics { contentDescription = "Retry unlock" },
            ) {
                Text("Try again")
            }
        },
    )
}

// ── Item list ──────────────────────────────────────────────────────────────────

@Composable
private fun VaultItemList(
    items: List<uniffi.nexus_core.VaultItem>,
    onDelete: (String) -> Unit,
) {
    LazyColumn(
        modifier            = Modifier.fillMaxSize(),
        contentPadding      = PaddingValues(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        items(items, key = { it.id }) { item ->
            VaultItemRow(item = item, onDelete = { onDelete(item.id) })
        }
    }
}

@Composable
private fun VaultItemRow(
    item: uniffi.nexus_core.VaultItem,
    onDelete: () -> Unit,
) {
    var showDeleteDialog by remember { mutableStateOf(false) }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete from vault?") },
            text = {
                Text(
                    "The encrypted copy will be permanently deleted. " +
                    "This cannot be undone.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { onDelete(); showDeleteDialog = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.semantics { contentDescription = "Confirm delete" },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteDialog = false },
                    modifier = Modifier.semantics { contentDescription = "Cancel" },
                ) { Text("Cancel") }
            },
        )
    }

    NexusCard(
        tone     = CardTone.Compact,
        modifier = Modifier.semantics { contentDescription = "Vault item: ${item.originalName}" },
    ) {
        Row(
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            // Opaque tile with indigo brand tint instead of plain surfaceVariant —
            // signals the vault's security theme at-a-glance. Decision #9 (opaque,
            // not blurred-thumbnail) is preserved; only the tint color changes.
            Box(
                modifier         = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(NexusIndigo.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector        = Icons.Default.Lock,
                    contentDescription = null,
                    tint               = NexusIndigo,
                    modifier           = Modifier.size(20.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text  = item.originalName.ifBlank { item.id.take(8) },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text  = "Sealed",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            IconButton(
                onClick  = { showDeleteDialog = true },
                modifier = Modifier.semantics { contentDescription = "Delete vault item" },
            ) {
                Icon(Icons.Default.Delete, contentDescription = null)
            }
        }
    }
}

// ── Enrollment dialog ──────────────────────────────────────────────────────────

/**
 * First-time vault enrollment dialog (decision #11, #12, #13).
 *
 * - Requires passphrase + confirmation + min 8 chars.
 * - Shows a permanent warning: forgetting the passphrase = files lost.
 */
@Composable
private fun EnrollmentDialog(
    onEnroll: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var passphrase by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }

    val isLongEnough = passphrase.length >= 8
    val matches = passphrase == confirmation
    val canEnroll = isLongEnough && matches && passphrase.isNotBlank()

    // Strength indicator: weak < 10 chars, medium 10–15, strong > 15
    val strength = when {
        passphrase.length >= 16 -> 1.0f
        passphrase.length >= 10 -> 0.6f
        passphrase.length >= 8  -> 0.3f
        else -> 0.0f
    }
    val strengthColor = when {
        strength >= 1.0f -> ConfidenceHigh   // green — semantic confidence-high
        strength >= 0.6f -> ConfidenceMedium // amber — semantic confidence-medium
        else             -> MaterialTheme.colorScheme.error
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create vault passphrase") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Permanent data-loss warning (decision #12)
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        text = "⚠️ If you forget this passphrase, your encrypted files cannot be recovered.",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }

                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("Passphrase (min 8 chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next,
                    ),
                    singleLine = true,
                    isError = passphrase.isNotBlank() && !isLongEnough,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "New passphrase" },
                )

                if (passphrase.isNotBlank()) {
                    LinearProgressIndicator(
                        progress = { strength },
                        color = strengthColor,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                OutlinedTextField(
                    value = confirmation,
                    onValueChange = { confirmation = it },
                    label = { Text("Confirm passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    singleLine = true,
                    isError = confirmation.isNotBlank() && !matches,
                    supportingText = {
                        if (confirmation.isNotBlank() && !matches) {
                            Text("Passphrases do not match")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Confirm passphrase" },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onEnroll(passphrase) },
                enabled = canEnroll,
                modifier = Modifier.semantics { contentDescription = "Create passphrase" },
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.semantics { contentDescription = "Cancel" },
            ) { Text("Cancel") }
        },
    )
}
