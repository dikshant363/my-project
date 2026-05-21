package com.nexusfiles.app.ui.settings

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nexusfiles.app.BuildConfig

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val prefs by viewModel.preferences.collectAsState()
    var showClearDialog by remember { mutableStateOf(false) }

    val currentTheme = if (prefs.darkMode) ThemeSetting.Dark else ThemeSetting.System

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
                    .padding(horizontal = 16.dp, vertical = 8.dp),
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Permissions", style = MaterialTheme.typography.bodyLarge)
                // Read-only display — no action.
                Text(
                    text = "Storage (read-only)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider()

            // ----------------------------------------------------------------
            // Data section
            // ----------------------------------------------------------------
            SectionHeader("Data")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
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
                    .padding(horizontal = 16.dp, vertical = 8.dp),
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
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Text(
                "AI Behaviour",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.primary,
            )

            // Trust level selector
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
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
                            onClick = { viewModel.setAiTrustLevel(idx) },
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
                    .padding(horizontal = 16.dp, vertical = 8.dp),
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
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeSegmentedButton(
    current: ThemeSetting,
    onSelect: (ThemeSetting) -> Unit,
) {
    val options = listOf(ThemeSetting.Light, ThemeSetting.System, ThemeSetting.Dark)
    val labels = listOf("Light", "System", "Dark")

    // MultiChoiceSegmentedButtonRow used in single-select mode.
    MultiChoiceSegmentedButtonRow(
        modifier = Modifier.semantics { contentDescription = "Theme selection: currently ${current.name}" },
    ) {
        options.forEachIndexed { index, theme ->
            SegmentedButton(
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                onCheckedChange = { onSelect(theme) },
                checked = current == theme,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Set theme to ${labels[index]}" },
            ) {
                Text(labels[index])
            }
        }
    }
}
