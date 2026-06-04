package com.nexusfiles.app.ui.home

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nexusfiles.app.ui.common.AnimatedCounter
import com.nexusfiles.app.ui.common.CardTone
import com.nexusfiles.app.ui.common.CategoryTile
import com.nexusfiles.app.ui.common.EmptyState
import com.nexusfiles.app.ui.common.NexusCard
import com.nexusfiles.app.ui.common.SectionHeader
import com.nexusfiles.app.ui.theme.NexusIndigo
import com.nexusfiles.app.ui.theme.Spacing
import com.nexusfiles.app.ui.theme.motionEmphasized
import com.nexusfiles.app.ui.theme.motionGentle
import com.nexusfiles.app.ui.theme.motionStandard
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onScanClick: () -> Unit = {},
    onDuplicatesClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onAiSetupClick: () -> Unit = {},
    onChatClick: () -> Unit = {},
    onKgClick: () -> Unit = {},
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

    // Permission launcher: on any permission granted, navigate to ScanScreen.
    // ScanScreen's own LaunchedEffect is the single scan trigger — we do NOT
    // call viewModel.scan() here to avoid a double-scan race condition where
    // both HomeViewModel and ScanViewModel write to ScanResultHolder.
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.any { it }) {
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
        // Crossfade spec is hoisted out of the transitionSpec lambda below
        // because that lambda is not @Composable — motionGentle() would not
        // be callable inside it.
        val crossfadeSpec = motionGentle<Float>()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // Crossfade between state branches so the Loading → HasData transition
            // (the most jarring artifact pre-E3) no longer hard-cuts.
            AnimatedContent(
                targetState    = uiState,
                transitionSpec = { fadeIn(crossfadeSpec) togetherWith fadeOut(crossfadeSpec) },
                label          = "homeState",
                contentKey     = { it::class },
            ) { state ->
                when (state) {
                    is HomeUiState.Idle -> IdleHomeContent(
                        onScanClick    = { launcher.launch(permissions) },
                        onAiSetupClick = onAiSetupClick,
                    )

                    is HomeUiState.Loading -> LoadingContent()

                    is HomeUiState.HasData -> DataHomeContent(
                        stats               = state.stats,
                        files               = state.files,
                        trustStats          = state.trustStats,
                        lastScanTimestampMs = state.lastScanTimestampMs,
                        onDuplicatesClick   = onDuplicatesClick,
                        onHistoryClick      = onHistoryClick,
                        onAiSetupClick      = onAiSetupClick,
                        onChatClick         = onChatClick,
                        onKgClick           = onKgClick,
                        onTrashClick        = onTrashClick,
                    )

                    is HomeUiState.Error -> ErrorContent(message = state.message)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Idle state — pre-scan first impression. Uses the EmptyState primitive.
// ---------------------------------------------------------------------------

@Composable
private fun IdleHomeContent(
    onScanClick: () -> Unit,
    onAiSetupClick: () -> Unit = {},
) {
    EmptyState(
        title        = "Your files, finally understood.",
        body         = "Tap below to scan your device. We'll classify everything locally — nothing leaves your phone.",
        illustration = {
            // 72dp brand circle — was a hardcoded #5C6BC0 pre-E3, now NexusIndigo.
            Canvas(
                modifier = Modifier
                    .size(72.dp)
                    .semantics { contentDescription = "Nexus Files app icon" },
            ) {
                drawCircle(color = NexusIndigo)
            }
        },
        action = {
            Column(
                horizontalAlignment   = Alignment.CenterHorizontally,
                verticalArrangement   = Arrangement.spacedBy(Spacing.md),
            ) {
                Button(
                    onClick  = onScanClick,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = "Scan device files" },
                ) {
                    Text("Scan My Files")
                }
                AiSetupBanner(onAiSetupClick = onAiSetupClick)
            }
        },
    )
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
            Spacer(modifier = Modifier.height(Spacing.sm))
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
    @Suppress("UNUSED_PARAMETER") files: List<uniffi.nexus_core.ClassifiedFile>,
    trustStats: uniffi.nexus_core.TrustStats? = null,
    lastScanTimestampMs: Long = 0L,
    onDuplicatesClick: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onHistoryClick: () -> Unit,
    onAiSetupClick: () -> Unit = {},
    onChatClick: () -> Unit = {},
    onKgClick: () -> Unit = {},
    onTrashClick: () -> Unit = {},
) {
    LazyColumn(
        modifier            = Modifier.fillMaxSize(),
        contentPadding      = PaddingValues(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        item { ChatInputBar(onChatClick = onChatClick) }
        item { AiSetupBanner(onAiSetupClick = onAiSetupClick) }
        item { StorageRingSection(stats = stats, lastScanTimestampMs = lastScanTimestampMs) }
        item {
            QuickActionsRow(
                onDuplicatesClick = onDuplicatesClick,
                onKgClick         = onKgClick,
                onTrashClick      = onTrashClick,
            )
        }
        trustStats?.let { ts ->
            item { TrustStatsSection(trustStats = ts) }
        }
        item { CategoryGrid(stats = stats) }
    }
}

// ---------------------------------------------------------------------------
// Storage ring — Hero card with animated arc + AnimatedCounter file count.
// ---------------------------------------------------------------------------

@Composable
private fun StorageRingSection(stats: StorageStats, lastScanTimestampMs: Long = 0L) {
    val primary  = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val error    = MaterialTheme.colorScheme.error

    val usedFraction = if (stats.totalBytes > 0L) {
        stats.usedBytes.toFloat() / stats.totalBytes.toFloat()
    } else 0f

    val ringColor = when {
        stats.totalBytes == 0L -> primary
        usedFraction > 0.90f   -> error
        usedFraction > 0.75f   -> tertiary
        else                   -> primary
    }

    // Animatable so the arc sweeps from 0 → target on first appearance + re-sweeps
    // on a new scan (when usedFraction changes). motionEmphasized<Float>() honors
    // isReduceMotion() by collapsing to snap.
    val arcSpec = motionEmphasized<Float>()
    val sweepProgress = remember { Animatable(0f) }
    LaunchedEffect(usedFraction) {
        sweepProgress.animateTo(usedFraction, animationSpec = arcSpec)
    }

    NexusCard(
        modifier = Modifier.semantics {
            contentDescription = "Storage: ${stats.fileCount} files indexed"
        },
        tone = CardTone.Hero,
    ) {
        Row(
            modifier              = Modifier.fillMaxWidth(),
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            Canvas(modifier = Modifier.size(120.dp)) {
                val strokePx = 16.dp.toPx()
                val inset    = strokePx / 2f
                val arcSize  = Size(size.width - strokePx, size.height - strokePx)
                val topLeft  = Offset(inset, inset)
                // Background track.
                drawArc(
                    color      = Color.LightGray,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter  = false,
                    topLeft    = topLeft,
                    size       = arcSize,
                    style      = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
                // Used arc — sweeps from 0 → usedFraction via Animatable above.
                if (sweepProgress.value > 0f) {
                    drawArc(
                        color      = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * sweepProgress.value,
                        useCenter  = false,
                        topLeft    = topLeft,
                        size       = arcSize,
                        style      = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
            }
            Column {
                Row(verticalAlignment = Alignment.Bottom) {
                    AnimatedCounter(
                        value = stats.fileCount,
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        text = " files",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
                Text(
                    text = if (stats.totalBytes > 0L)
                        "${formatBytes(stats.usedBytes)} used"
                    else
                        "${formatBytes(stats.usedBytes)} indexed",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (lastScanTimestampMs > 0L) {
                    Text(
                        text  = "Scanned ${formatRelativeTime(lastScanTimestampMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// "More" actions row — secondary destinations that don't get a primary tab.
// ---------------------------------------------------------------------------

@Composable
private fun QuickActionsRow(
    onDuplicatesClick: () -> Unit,
    onKgClick: () -> Unit = {},
    onTrashClick: () -> Unit = {},
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        SectionHeader(title = "More")
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            modifier              = Modifier.fillMaxWidth(),
        ) {
            SuggestionChip(
                onClick  = onDuplicatesClick,
                label    = { Text("Duplicates") },
                icon     = { Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Find duplicate files" },
            )
            SuggestionChip(
                onClick  = onKgClick,
                label    = { Text("Knowledge") },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "View knowledge graph" },
            )
            SuggestionChip(
                onClick  = onTrashClick,
                label    = { Text("Trash") },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "View trash" },
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Category grid — 2-column LazyVerticalGrid of CategoryTile, staggered entry.
// ---------------------------------------------------------------------------

@Composable
private fun CategoryGrid(stats: StorageStats) {
    val categories = stats.usedByCategory.entries.toList()
    if (categories.isEmpty()) return

    SectionHeader(title = "Categories")
    Spacer(modifier = Modifier.height(Spacing.sm))

    // Height-bound the inner grid so the outer LazyColumn handles scrolling.
    val rowCount   = (categories.size + 1) / 2
    val itemHeight = 80.dp
    val spacing    = Spacing.sm
    val gridHeight = itemHeight * rowCount + spacing * (rowCount - 1).coerceAtLeast(0)

    LazyVerticalGrid(
        columns               = GridCells.Fixed(2),
        modifier              = Modifier
            .fillMaxWidth()
            .height(gridHeight),
        verticalArrangement   = Arrangement.spacedBy(spacing),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        userScrollEnabled     = false,
    ) {
        items(categories, key = { it.key }) { entry ->
            // Compute item index from category key for the stagger.
            val index = categories.indexOf(entry).coerceAtLeast(0)
            StaggeredTile(index = index) {
                CategoryTile(
                    category   = entry.key,
                    bytesLabel = formatBytes(entry.value),
                )
            }
        }
    }
}

/**
 * Wraps content in an `AnimatedVisibility` that fades+slides in on first
 * appearance, delayed by `index × 30ms` so a grid of tiles cascades into view.
 * Reduce-motion: both transitions collapse to a snap.
 */
@Composable
private fun StaggeredTile(index: Int, content: @Composable () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index * 30L)
        visible = true
    }
    AnimatedVisibility(
        visible = visible,
        enter   = fadeIn(motionStandard()) + slideInVertically(
            animationSpec  = motionStandard(),
            initialOffsetY = { it / 4 },
        ) + expandVertically(animationSpec = motionStandard()),
    ) {
        content()
    }
}

// ---------------------------------------------------------------------------
// Trust stats — both L0 and L1 now use NexusCard(Stat) for consistency.
// ---------------------------------------------------------------------------

@Composable
private fun TrustStatsSection(trustStats: uniffi.nexus_core.TrustStats) {
    when {
        trustStats.currentLevel == "L0" && trustStats.proposalsToL1 > 0u -> {
            NexusCard(
                tone     = CardTone.Stat,
                modifier = Modifier.semantics {
                    contentDescription =
                        "Trust building: ${trustStats.approved} of 50 approvals"
                },
            ) {
                Column {
                    Text("Building AI trust", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(Spacing.xs))
                    LinearProgressIndicator(
                        progress = { trustStats.approved.toFloat() / 50f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        "${trustStats.approved}/50 approvals — approve suggestions to unlock AI Assistant",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
        trustStats.currentLevel == "L1" -> {
            NexusCard(
                tone     = CardTone.Stat,
                modifier = Modifier.semantics { contentDescription = "AI Assistant is active" },
            ) {
                Row(
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Icon(
                        imageVector        = Icons.Filled.Verified,
                        contentDescription = null,
                        tint               = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("AI Assistant active", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text  = "Approved suggestions can auto-apply",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        else -> { /* L2 or no card needed */ }
    }
}

// ---------------------------------------------------------------------------
// Chat input bar — intentionally NOT migrated to NexusCard.
// The Surface(shape=large, surfaceVariant) pattern is correct for a fake
// search affordance; NexusCard adds inner padding it doesn't need.
// ---------------------------------------------------------------------------

@Composable
private fun ChatInputBar(onChatClick: () -> Unit) {
    Surface(
        shape    = MaterialTheme.shapes.large,
        color    = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onChatClick)
            .semantics { contentDescription = "Ask anything about your files — tap to open chat" },
    ) {
        Row(
            modifier              = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = 14.dp),
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Icon(
                Icons.Default.Search,
                contentDescription = null,
                tint               = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text  = "Ask anything about your files…",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// AI Setup banner — migrated to NexusCard(Default, onClick).
// ---------------------------------------------------------------------------

@Composable
private fun AiSetupBanner(onAiSetupClick: () -> Unit) {
    NexusCard(
        modifier = Modifier.semantics {
            contentDescription = "Set up AI features — tap to download models"
        },
        tone    = CardTone.Default,
        onClick = onAiSetupClick,
    ) {
        Row(
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            modifier              = Modifier.fillMaxWidth(),
        ) {
            Icon(
                Icons.Default.Star,
                contentDescription = null,
                tint               = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text  = "Set up AI features",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text  = "Download models to enable semantic search and chat",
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
    bytes >= 1_048_576L     -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1_024L         -> "%.1f KB".format(bytes / 1_024.0)
    else                    -> "$bytes B"
}

/**
 * "Just now" / "Nm ago" / "Nh ago" / "Nd ago" / absolute date for older.
 * English-only for now.
 */
private fun formatRelativeTime(epochMs: Long): String {
    val diffMs = System.currentTimeMillis() - epochMs
    if (diffMs < 0L) return "just now"
    val seconds = diffMs / 1_000L
    val minutes = seconds / 60L
    val hours   = minutes / 60L
    val days    = hours / 24L
    return when {
        seconds < 60L -> "just now"
        minutes < 60L -> "${minutes}m ago"
        hours < 24L   -> "${hours}h ago"
        days < 7L     -> "${days}d ago"
        else          -> "over a week ago"
    }
}
