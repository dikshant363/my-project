package com.nexusfiles.app.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import com.nexusfiles.app.ui.theme.Spacing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nexusfiles.app.BuildConfig
import com.nexusfiles.app.data.ScanScope
import com.nexusfiles.app.data.THEME_DARK
import com.nexusfiles.app.data.THEME_LIGHT
import com.nexusfiles.app.data.THEME_SYSTEM

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val prefs by viewModel.preferences.collectAsState()
    var showClearDialog by remember { mutableStateOf(false) }
    // Shown before the user can enable L2 Autopilot — explicit opt-in required (PRD §12.1).
    var showL2ConfirmDialog by remember { mutableStateOf(false) }

    // Map the 3-way int to enum; previously was a boolean so only Dark/System were possible.
    val currentTheme = when (prefs.themeSetting) {
        THEME_LIGHT -> ThemeSetting.Light
        THEME_DARK  -> ThemeSetting.Dark
        else        -> ThemeSetting.System
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Go back" },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            // ----------------------------------------------------------------
            // Appearance section
            // ----------------------------------------------------------------
            SectionHeader("Appearance")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Theme", style = MaterialTheme.typography.bodyLarge)
                ThemeSegmentedButton(
                    current = currentTheme,
                    onSelect = viewModel::setTheme,
                )
            }
            HorizontalDivider()

            // ----------------------------------------------------------------
            // Storage section
            // ----------------------------------------------------------------
            SectionHeader("Storage")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                FullFileAccessRow(viewModel = viewModel)
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Permissions", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "Granted at install (legacy)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider()

            // ----------------------------------------------------------------
            // Scan Scope section
            // ----------------------------------------------------------------
            SectionHeader("What to Organize")
            Text(
                text = "AI Organize only surfaces suggestions for selected categories. App files and hidden system files are always excluded.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
            )
            ScanScopeSection(
                scope = prefs.scanScope,
                onScopeChanged = { viewModel.setScanScope(it) },
            )
            HorizontalDivider()

            // ----------------------------------------------------------------
            // Data section
            // ----------------------------------------------------------------
            SectionHeader("Data")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Clear app data", style = MaterialTheme.typography.bodyLarge)
                Button(
                    onClick = { showClearDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = "Clear all app data" },
                ) {
                    Text("Clear")
                }
            }
            HorizontalDivider()

            // ----------------------------------------------------------------
            // About section
            // ----------------------------------------------------------------
            SectionHeader("About")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Version", style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = BuildConfig.VERSION_NAME,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics {
                        contentDescription = "App version ${BuildConfig.VERSION_NAME}"
                    },
                )
            }
            // ── AI section ──────────────────────────────────────────────────────────────
            HorizontalDivider(modifier = Modifier.padding(vertical = Spacing.sm))
            Text(
                "AI Behaviour",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                color = MaterialTheme.colorScheme.primary,
            )

            // Trust level selector
            Column(modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
                Text("Trust Level", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Controls how much the AI can act autonomously.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                )
                Spacer(Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "AI trust level selector" },
                ) {
                    listOf("Observer", "Assistant", "Autopilot").forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = prefs.aiTrustLevel == idx,
                            onClick = {
                                if (idx == 2 && prefs.aiTrustLevel != 2) {
                                    // L2 Autopilot requires explicit confirmation (PRD §12.1)
                                    showL2ConfirmDialog = true
                                } else {
                                    viewModel.setAiTrustLevel(idx)
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .semantics { contentDescription = "$label trust level" },
                        ) {
                            Text(label)
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                val levelDesc = when (prefs.aiTrustLevel) {
                    0 -> "AI suggests only — you approve every action."
                    1 -> "AI auto-applies high-confidence actions (earned after 50 approvals)."
                    2 -> "AI handles most organization automatically. You review daily digest."
                    else -> ""
                }
                Text(levelDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            }

            // KG building toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Build Knowledge Graph", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Learns topics from your files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
                Switch(
                    checked = !prefs.kgBuildingPaused,
                    onCheckedChange = { enabled -> viewModel.setKgBuildingPaused(!enabled) },
                    modifier = Modifier.semantics { contentDescription = "Enable knowledge graph building" },
                )
            }
            HorizontalDivider()
        }

        // L2 Autopilot opt-in confirmation — per PRD §12.1 "User opt-in only, never default"
        if (showL2ConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showL2ConfirmDialog = false },
                title = { Text("Enable Autopilot?") },
                text = {
                    Text(
                        "Autopilot lets the AI automatically organise files without asking you first. " +
                        "All actions are still reversible. " +
                        "You can switch back to Observer or Assistant at any time.",
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.setAiTrustLevel(2)
                            showL2ConfirmDialog = false
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Confirm enable autopilot" },
                    ) { Text("Enable Autopilot") }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showL2ConfirmDialog = false },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Cancel" },
                    ) { Text("Cancel") }
                },
            )
        }

        // Confirmation dialog for "Clear app data"
        if (showClearDialog) {
            AlertDialog(
                onDismissRequest = { showClearDialog = false },
                title = { Text("Clear app data?") },
                text = { Text("This will reset all preferences and scan history. Your files will not be deleted.") },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.clearAppData()
                            showClearDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Confirm clear app data" },
                    ) {
                        Text("Clear")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showClearDialog = false },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Cancel clear app data" },
                    ) {
                        Text("Cancel")
                    }
                },
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    // Delegate to the shared design-system primitive so Settings sections
    // pick up the consistent rhythm used on every other screen.
    com.nexusfiles.app.ui.common.SectionHeader(
        title    = title,
        modifier = Modifier.padding(horizontal = Spacing.md),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullFileAccessRow(viewModel: SettingsViewModel) {
    var hasAccess by remember { mutableStateOf(viewModel.hasFullFileAccess()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    // Re-check when user returns from system Settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAccess = viewModel.hasFullFileAccess()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    ListItem(
        headlineContent = { Text("Full file access") },
        supportingContent = {
            Text(
                if (hasAccess)
                    "Granted — Nexus Files can move any file on this device."
                else
                    "Not granted — file moves will fail. Tap to open Settings.",
                style = MaterialTheme.typography.bodySmall,
            )
        },
        trailingContent = {
            if (hasAccess) {
                Badge(containerColor = MaterialTheme.colorScheme.tertiary) {
                    Text("Granted", style = MaterialTheme.typography.labelSmall)
                }
            } else {
                FilledTonalButton(
                    onClick = {
                        viewModel.fullFileAccessIntent(context)?.let {
                            context.startActivity(it)
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = "Open full file access settings" },
                ) { Text("Grant") }
            }
        },
        modifier = Modifier.semantics {
            contentDescription = if (hasAccess)
                "Full file access: granted"
            else
                "Full file access: not granted. Tap Grant to open settings."
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeSegmentedButton(
    current: ThemeSetting,
    onSelect: (ThemeSetting) -> Unit,
) {
    val options = listOf(ThemeSetting.Light, ThemeSetting.System, ThemeSetting.Dark)
    val labels  = listOf("Light", "System", "Dark")

    SingleChoiceSegmentedButtonRow(
        modifier = Modifier.semantics { contentDescription = "Theme selection: currently ${current.name}" },
    ) {
        options.forEachIndexed { index, theme ->
            SegmentedButton(
                selected = current == theme,
                onClick  = { onSelect(theme) },
                shape    = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Set theme to ${labels[index]}" },
            ) {
                Text(labels[index])
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Scan Scope section
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Six toggle rows — one per optional category.
 * Photos / Videos / Documents / Audio are ON by default and labelled as such.
 * Archives / Downloads / Other are OFF by default.
 */
@Composable
private fun ScanScopeSection(
    scope: ScanScope,
    onScopeChanged: (ScanScope) -> Unit,
) {
    data class ScopeItem(
        val label: String,
        val description: String,
        val enabled: Boolean,
        val onToggle: (Boolean) -> Unit,
    )

    val items = listOf(
        ScopeItem("Photos & Images", "JPG, PNG, HEIC, GIF, WebP…", scope.includePhotos) {
            onScopeChanged(scope.copy(includePhotos = it))
        },
        ScopeItem("Videos", "MP4, MOV, MKV, AVI…", scope.includeVideos) {
            onScopeChanged(scope.copy(includeVideos = it))
        },
        ScopeItem("Documents", "PDF, DOC, DOCX, XLSX, PPT…", scope.includeDocuments) {
            onScopeChanged(scope.copy(includeDocuments = it))
        },
        ScopeItem("Music & Audio", "MP3, FLAC, AAC, WAV, OGG…", scope.includeAudio) {
            onScopeChanged(scope.copy(includeAudio = it))
        },
        ScopeItem("Archives", "ZIP, RAR, 7z, TAR…", scope.includeArchives) {
            onScopeChanged(scope.copy(includeArchives = it))
        },
        ScopeItem("Downloads", "All files in the Downloads folder", scope.includeDownloads) {
            onScopeChanged(scope.copy(includeDownloads = it))
        },
        ScopeItem("Other files", "Anything not matched above", scope.includeOther) {
            onScopeChanged(scope.copy(includeOther = it))
        },
    )

    Column {
        items.forEach { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.label, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        item.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = item.enabled,
                    onCheckedChange = item.onToggle,
                    modifier = Modifier.semantics {
                        contentDescription = "${item.label}: ${if (item.enabled) "on" else "off"}"
                    },
                )
            }
        }
    }
}
