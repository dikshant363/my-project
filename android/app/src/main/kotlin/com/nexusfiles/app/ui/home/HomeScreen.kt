package com.nexusfiles.app.ui.home

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onScanClick: () -> Unit = {},
    onSuggestionsClick: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    onDuplicatesClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onAiSetupClick: () -> Unit = {},
    onChatClick: () -> Unit = {},
    onKgClick: () -> Unit = {},
    onVaultClick: () -> Unit = {},
    onTrashClick: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    // Select the appropriate permissions depending on API level.
    val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO,
        )
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.any { it }) {
            viewModel.scan()
            onScanClick()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Nexus Files") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
                actions = {
                    IconButton(
                        onClick = onSettingsClick,
                        modifier = Modifier
                            .size(48.dp)
                            .semantics { contentDescription = "Open settings" },
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null)
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = { Text("Scan") },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                onClick = { launcher.launch(permissions) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Start a new file scan" },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when (val state = uiState) {
                is HomeUiState.Idle -> IdleHomeContent(
                    onScanClick = { launcher.launch(permissions) },
                    onAiSetupClick = onAiSetupClick,
                )

                is HomeUiState.Loading -> LoadingContent()

                is HomeUiState.HasData -> DataHomeContent(
                    stats = state.stats,
                    files = state.files,
                    trustStats = state.trustStats,
                    onSuggestionsClick = onSuggestionsClick,
                    onSearchClick = onSearchClick,
                    onDuplicatesClick = onDuplicatesClick,
                    onHistoryClick = onHistoryClick,
                    onAiSetupClick = onAiSetupClick,
                    onChatClick = onChatClick,
                    onKgClick = onKgClick,
                    onVaultClick = onVaultClick,
                    onTrashClick = onTrashClick,
                )

                is HomeUiState.Error -> ErrorContent(message = state.message)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Sub-composables
// ---------------------------------------------------------------------------

@Composable
private fun IdleHomeContent(
    onScanClick: () -> Unit,
    onAiSetupClick: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // App icon placeholder — 72dp canvas circle in primary color.
        Canvas(
            modifier = Modifier
                .size(72.dp)
                .semantics { contentDescription = "Nexus Files app icon" },
        ) {
            drawCircle(color = Color(0xFF5C6BC0))
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "Your files, finally understood.",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = onScanClick,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .semantics { contentDescription = "Scan device files" },
        ) {
            Text("Scan My Files")
        }
        Spacer(modifier = Modifier.height(16.dp))
        AiSetupBanner(onAiSetupClick = onAiSetupClick)
    }
}

@Composable
private fun LoadingContent() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                modifier = Modifier.semantics {
                    contentDescription = "Scanning files, please wait"
                },
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text("Scanning…")
        }
    }
}

@Composable
private fun ErrorContent(message: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = "Error: $message",
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics {
                contentDescription = "Scan error: $message"
            },
        )
    }
}

@Composable
private fun DataHomeContent(
    stats: StorageStats,
    files: List<uniffi.nexus_core.ClassifiedFile>,
    trustStats: uniffi.nexus_core.TrustStats? = null,
    onSuggestionsClick: () -> Unit,
    onSearchClick: () -> Unit,
    onDuplicatesClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onAiSetupClick: () -> Unit = {},
    onChatClick: () -> Unit = {},
    onKgClick: () -> Unit = {},
    onVaultClick: () -> Unit = {},
    onTrashClick: () -> Unit = {},
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { ChatInputBar(onChatClick = onChatClick) }
        item { AiSetupBanner(onAiSetupClick = onAiSetupClick) }
        item { StorageRingSection(stats = stats) }
        item {
            QuickActionsRow(
                onSuggestionsClick = onSuggestionsClick,
                onDuplicatesClick = onDuplicatesClick,
                onSearchClick = onSearchClick,
                onKgClick = onKgClick,
                onVaultClick = onVaultClick,
                onTrashClick = onTrashClick,
            )
        }
        // Trust stats card — only shown when building toward L1
        trustStats?.let { ts ->
            item { TrustStatsSection(trustStats = ts) }
        }
        item { CategoryGrid(stats = stats) }
    }
}

@Composable
private fun StorageRingSection(stats: StorageStats) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val error = MaterialTheme.colorScheme.error

    val usedFraction = if (stats.totalBytes > 0L) {
        stats.usedBytes.toFloat() / stats.totalBytes.toFloat()
    } else 0f

    val ringColor = when {
        stats.totalBytes == 0L -> primary
        usedFraction > 0.90f -> error
        usedFraction > 0.75f -> tertiary
        else -> primary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "Storage: ${stats.fileCount} files indexed"
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Canvas(modifier = Modifier.size(120.dp)) {
                val strokePx = 16.dp.toPx()
                val inset = strokePx / 2f
                val arcSize = Size(size.width - strokePx, size.height - strokePx)
                val topLeft = Offset(inset, inset)
                // Background track
                drawArc(
                    color = Color.LightGray,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
                // Used arc
                if (usedFraction > 0f) {
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * usedFraction,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
            }
            Column {
                Text(
                    text = "${stats.fileCount} files",
                    style = MaterialTheme.typography.headlineSmall,
                )
                if (stats.totalBytes > 0L) {
                    Text(
                        text = "${formatBytes(stats.usedBytes)} used",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "${formatBytes(stats.usedBytes)} indexed",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionsRow(
    onSuggestionsClick: () -> Unit,
    onDuplicatesClick: () -> Unit,
    onSearchClick: () -> Unit,
    onKgClick: () -> Unit = {},
    onVaultClick: () -> Unit = {},
    onTrashClick: () -> Unit = {},
) {
    // Two rows of chips so they don't overflow on narrow screens
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            SuggestionChip(
                onClick = onSuggestionsClick,
                label = { Text("Suggestions") },
                icon = { Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "View AI organize suggestions" },
            )
            SuggestionChip(
                onClick = onDuplicatesClick,
                label = { Text("Duplicates") },
                icon = { Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Find duplicate files" },
            )
            SuggestionChip(
                onClick = onSearchClick,
                label = { Text("Search") },
                icon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Search files" },
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            SuggestionChip(
                onClick = onKgClick,
                label = { Text("Knowledge") },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "View knowledge graph" },
            )
            SuggestionChip(
                onClick = onVaultClick,
                label = { Text("Vault") },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Open secure vault" },
            )
            SuggestionChip(
                onClick = onTrashClick,
                label = { Text("Trash") },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "View trash" },
            )
        }
    }
}

@Composable
private fun CategoryGrid(stats: StorageStats) {
    val categories = stats.usedByCategory.entries.toList()
    if (categories.isEmpty()) return

    Text(
        text = "Categories",
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(bottom = 8.dp),
    )
    // LazyVerticalGrid inside a LazyColumn requires a fixed height; use a
    // calculated height based on row count so the outer scroll handles paging.
    val rowCount = (categories.size + 1) / 2
    val itemHeight = 80.dp
    val spacing = 8.dp
    val gridHeight = itemHeight * rowCount + spacing * (rowCount - 1).coerceAtLeast(0)
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier
            .fillMaxWidth()
            .height(gridHeight),
        verticalArrangement = Arrangement.spacedBy(spacing),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        userScrollEnabled = false, // outer LazyColumn handles scrolling
    ) {
        items(categories, key = { it.key }) { (category, bytes) ->
            CategoryCard(category = category, bytes = bytes)
        }
    }
}

@Composable
private fun CategoryCard(category: String, bytes: Long) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 80.dp)
            .semantics { contentDescription = "$category: ${formatBytes(bytes)}" },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(text = category, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = formatBytes(bytes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Trust Stats Section
// ---------------------------------------------------------------------------

@Composable
private fun TrustStatsSection(trustStats: uniffi.nexus_core.TrustStats) {
    when {
        trustStats.currentLevel == "L0" && trustStats.proposalsToL1 > 0u -> {
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription =
                            "Trust building: ${trustStats.approved} of 50 approvals"
                    }
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Building AI trust", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { trustStats.approved.toFloat() / 50f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${trustStats.approved}/50 approvals — approve suggestions to unlock AI Assistant",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
        trustStats.currentLevel == "L1" -> {
            SuggestionChip(
                onClick = {},
                label = { Text("AI Assistant active") },
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .semantics { contentDescription = "AI Assistant is active" }
            )
        }
        else -> { /* L2 or no card needed */ }
    }
}

// ---------------------------------------------------------------------------
// Chat Input Bar
// ---------------------------------------------------------------------------

/**
 * A tappable bar on the Home screen that navigates to the Chat screen.
 * Renders like a search/input field but acts as a button — it never
 * accepts keyboard input itself.
 */
@Composable
private fun ChatInputBar(onChatClick: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onChatClick)
            .semantics { contentDescription = "Ask anything about your files — tap to open chat" },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                Icons.Default.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Ask anything about your files…",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// AI Setup Banner
// ---------------------------------------------------------------------------

/**
 * Shown on the home screen when AI models have not been downloaded yet.
 * Tapping it navigates to the ModelSetup screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiSetupBanner(onAiSetupClick: () -> Unit) {
    ElevatedCard(
        onClick = onAiSetupClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics { contentDescription = "Set up AI features — tap to download models" },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                Icons.Default.Star,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Set up AI features",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "Download models to enable semantic search and chat",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Helpers
// ---------------------------------------------------------------------------

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> "%.1f GB".format(bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1_024L -> "%.1f KB".format(bytes / 1_024.0)
    else -> "$bytes B"
}
