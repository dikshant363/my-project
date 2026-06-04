package com.nexusfiles.app.ui.suggestions

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.SentimentSatisfied
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nexusfiles.app.ui.common.AnimatedCounter
import com.nexusfiles.app.ui.common.CardTone
import com.nexusfiles.app.ui.common.EmptyState
import com.nexusfiles.app.ui.common.NexusCard
import com.nexusfiles.app.ui.common.iconForCategory
import com.nexusfiles.app.ui.common.rememberHaptics
import com.nexusfiles.app.ui.theme.ConfidenceHigh
import com.nexusfiles.app.ui.theme.ConfidenceMedium
import com.nexusfiles.app.ui.theme.PathTextStyle
import com.nexusfiles.app.ui.theme.Spacing
import com.nexusfiles.app.ui.theme.categoryColor
import com.nexusfiles.app.ui.theme.motionGentle
import com.nexusfiles.app.ui.theme.motionStandard
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuggestionsScreen(
    onBack: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    viewModel: SuggestionsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val trustLevel by viewModel.aiTrustLevel.collectAsState()
    val permissionRequired by viewModel.permissionRequired.collectAsState()
    val lastError by viewModel.lastError.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = rememberHaptics()

    // Show batch-error snackbar without replacing the whole screen state.
    LaunchedEffect(lastError) {
        val msg = lastError ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = msg,
            actionLabel = "Dismiss",
        )
        if (result == SnackbarResult.ActionPerformed || result == SnackbarResult.Dismissed) {
            viewModel.clearLastError()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("AI Organize") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Go back" },
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                        )
                    }
                },
            )
        },
        bottomBar = {
            val loaded = uiState as? SuggestionsUiState.Loaded
            if (loaded != null && loaded.lastBatchActionIds.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            haptics.warn()
                            viewModel.undoLastBatch()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Undo last batch of approvals" },
                    ) {
                        Text("Undo Last Batch")
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // ── Permission banner ────────────────────────────────────────────
            if (permissionRequired) {
                PermissionRequiredBanner(
                    onGrantClick = {
                        val intent = Intent(
                            android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            android.net.Uri.parse("package:${context.packageName}"),
                        )
                        context.startActivity(intent)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // ── Main content ─────────────────────────────────────────────────
            // Crossfade spec is hoisted out of the AnimatedContent
            // transitionSpec lambda because that lambda is not @Composable.
            val crossfadeSpec = motionGentle<Float>()
            Box(modifier = Modifier.fillMaxSize()) {
                AnimatedContent(
                    targetState    = uiState,
                    transitionSpec = { fadeIn(crossfadeSpec) togetherWith fadeOut(crossfadeSpec) },
                    label          = "suggestionsState",
                    contentKey     = { it::class },
                ) { state ->
                    when (state) {
                        is SuggestionsUiState.Loading -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.semantics {
                                        contentDescription = "Loading suggestions"
                                    },
                                )
                            }
                        }

                        is SuggestionsUiState.Empty -> {
                            EmptyContent(
                                scopeFilteredAll     = state.scopeFilteredAll,
                                onNavigateToSettings = onNavigateToSettings,
                            )
                        }

                        is SuggestionsUiState.Loaded -> {
                            LoadedContent(
                                state        = state,
                                trustLevel   = trustLevel,
                                onApprove    = { s ->
                                    haptics.confirm()
                                    viewModel.approveSuggestion(s)
                                },
                                onReject     = viewModel::rejectSuggestion,
                                onApproveAll = viewModel::approveAll,
                            )
                        }

                        is SuggestionsUiState.Error -> {
                            ErrorContent(message = state.message, onRetry = viewModel::retry)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun LoadedContent(
    state: SuggestionsUiState.Loaded,
    trustLevel: Int,
    onApprove: (uniffi.nexus_core.OrganizeSuggestion) -> Unit,
    onReject: (uniffi.nexus_core.OrganizeSuggestion) -> Unit,
    onApproveAll: () -> Unit,
) {
    val pendingCount = state.pending.count {
        it.filePath !in state.approvedIds && it.filePath !in state.rejectedIds
    }

    // Pre-bucket by category in display order (already sorted by category+confidence
    // in SuggestionsViewModel). Preserving insertion order via LinkedHashMap.
    val grouped: Map<String, List<uniffi.nexus_core.OrganizeSuggestion>> =
        state.pending.groupByTo(LinkedHashMap()) { it.category.ifBlank { "Other" } }

    LazyColumn(
        contentPadding      = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
        modifier            = Modifier.fillMaxSize(),
    ) {
        // L1/L2 trust indicator card — promoted from a floating SuggestionChip
        // to NexusCard(Stat) so it matches the Home screen's L1 treatment.
        if (trustLevel >= 1) {
            item(key = "trust") {
                NexusCard(
                    tone     = CardTone.Stat,
                    modifier = Modifier.semantics { contentDescription = "AI trust level indicator" },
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
                        Text(
                            text  = if (trustLevel == 1) "AI Assistant active" else "AI Autopilot active",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
        }

        // Header row with animated pending count + Approve All
        item(key = "header") {
            Row(
                modifier              = Modifier.fillMaxWidth(),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    AnimatedCounter(
                        value = pendingCount,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text  = " files to organize",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Button(
                    onClick  = onApproveAll,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = "Approve all suggestions" },
                ) {
                    Text("Approve All")
                }
            }
        }

        // Stagger index counter — advance as items emit so they cascade in
        // even across category groups (one continuous wave, not per-bucket).
        var staggerIndex = 0
        grouped.forEach { (category, categoryItems) ->
            stickyHeader(key = "header_$category") {
                CategoryHeader(category = category, count = categoryItems.size)
            }
            items(categoryItems, key = { it.filePath }) { suggestion ->
                val thisIndex = staggerIndex++
                StaggeredItem(index = thisIndex) {
                    SuggestionItemWithSwipe(
                        suggestion = suggestion,
                        isApproved = suggestion.filePath in state.approvedIds,
                        isRejected = suggestion.filePath in state.rejectedIds,
                        onApprove  = { onApprove(suggestion) },
                        onReject   = { onReject(suggestion) },
                    )
                }
            }
        }
    }
}

/**
 * Per-item entrance wrapper. Triggers `visible = true` exactly once via a
 * `LaunchedEffect(Unit)` with an `index × 30ms` delay, then never toggles
 * back. This is critical for compatibility with `SwipeToDismissBox` — toggling
 * visibility during a swipe would collide with the dismiss animation
 * (known Compose 1.6–1.7 nesting issue surfaced in the Phase E3 architect review).
 */
@Composable
private fun StaggeredItem(index: Int, content: @Composable () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index * 30L)
        visible = true
    }
    AnimatedVisibility(
        visible = visible,
        enter   = fadeIn(motionStandard()) +
            slideInVertically(animationSpec = motionStandard(), initialOffsetY = { it / 4 }) +
            expandVertically(animationSpec = motionStandard()),
    ) {
        content()
    }
}

@Composable
private fun CategoryHeader(category: String, count: Int) {
    val tint = categoryColor(category)
    Surface(
        color    = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "$category category, $count items" },
    ) {
        Row(
            modifier              = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            // Tinted 28dp icon container — color signal for the category at
            // a glance, matching the CategoryTile pattern on Home.
            Box(
                modifier         = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector        = iconForCategory(category),
                    contentDescription = null,
                    modifier           = Modifier.size(16.dp),
                    tint               = tint,
                )
            }
            Text(
                text     = category,
                style    = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Text(
                text  = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SuggestionItemWithSwipe(
    suggestion: uniffi.nexus_core.OrganizeSuggestion,
    isApproved: Boolean,
    isRejected: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    val swipeState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    onApprove()
                    false // keep in list (we manage visibility via approvedIds)
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    onReject()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        },
    )

    SwipeToDismissBox(
        state = swipeState,
        backgroundContent = {
            // Background hint — green for approve, red for reject.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentAlignment = when (swipeState.dismissDirection) {
                    SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                    else -> Alignment.CenterEnd
                },
            ) {
                Text(
                    text = if (swipeState.dismissDirection == SwipeToDismissBoxValue.StartToEnd)
                        "Approve" else "Reject",
                    color = if (swipeState.dismissDirection == SwipeToDismissBoxValue.StartToEnd)
                        ConfidenceHigh else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
        modifier = Modifier.semantics {
            contentDescription = "Suggestion: move ${suggestion.fileName} to ${suggestion.suggestedFolder}. Swipe right to approve, left to reject."
        },
    ) {
        SuggestionCard(
            suggestion = suggestion,
            isApproved = isApproved,
            isRejected = isRejected,
        )
    }
}

@Composable
private fun SuggestionCard(
    suggestion: uniffi.nexus_core.OrganizeSuggestion,
    isApproved: Boolean,
    isRejected: Boolean,
) {
    val confidence = suggestion.confidence.roundToInt()
    val chipColor = when {
        confidence >= 85 -> ConfidenceHigh
        confidence >= 60 -> ConfidenceMedium
        else             -> MaterialTheme.colorScheme.error
    }

    var expanded by remember(suggestion.filePath) { mutableStateOf(false) }
    val toggleAction = if (expanded) "Collapse" else "Expand"

    NexusCard(
        modifier = Modifier
            .heightIn(min = 72.dp)
            .semantics {
                contentDescription = "$toggleAction details for ${suggestion.fileName}"
            },
        tone    = CardTone.Default,
        onClick = { expanded = !expanded },
    ) {
        Column {
            // Row 1: filename + confidence chip + expand affordance
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = suggestion.fileName,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                SuggestionChip(
                    onClick = {},
                    label = { Text("$confidence%") },
                    colors = SuggestionChipDefaults.suggestionChipColors(
                        labelColor = chipColor,
                    ),
                    modifier = Modifier.heightIn(min = 32.dp),
                )
                Spacer(modifier = Modifier.size(4.dp))
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Row 2: destination (always visible — this is the actionable info)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "→ ${suggestion.suggestedFolder}/${suggestion.suggestedName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
            // Row 3: source path (only visible when expanded) — uses JetBrains Mono
            if (expanded) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text  = "From: ${suggestion.filePath}",
                    style = PathTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isApproved) {
                Text(
                    text = "Approved",
                    style = MaterialTheme.typography.labelSmall,
                    color = ConfidenceHigh,
                )
            } else if (isRejected) {
                Text(
                    text = "Rejected",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun EmptyContent(
    scopeFilteredAll: Boolean,
    onNavigateToSettings: () -> Unit,
) {
    if (scopeFilteredAll) {
        EmptyState(
            title        = "No suggestions in your selected categories",
            body         = "Broaden your scope in Settings → What to Organize.",
            illustration = {
                // Tinted "filter" icon — implies "filtered out" without an asset.
                Box(
                    modifier         = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector        = Icons.Filled.Settings,
                        contentDescription = null,
                        modifier           = Modifier.size(32.dp),
                        tint               = MaterialTheme.colorScheme.primary,
                    )
                }
            },
            action = {
                FilledTonalButton(
                    onClick  = onNavigateToSettings,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = "Open Settings to adjust scope" },
                ) {
                    Icon(
                        imageVector        = Icons.Filled.Settings,
                        contentDescription = null,
                        modifier           = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(Spacing.sm))
                    Text("Open Settings")
                }
            },
        )
    } else {
        EmptyState(
            title        = "All files are well organized",
            body         = "Nothing for the AI to suggest right now. Run a fresh scan whenever you add new files.",
            illustration = {
                // Smiley/satisfied icon tinted with success-green to signal "we're good".
                Box(
                    modifier         = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(ConfidenceHigh.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector        = Icons.Filled.SentimentSatisfied,
                        contentDescription = null,
                        modifier           = Modifier.size(32.dp),
                        tint               = ConfidenceHigh,
                    )
                }
            },
        )
    }
}

@Composable
private fun PermissionRequiredBanner(
    onGrantClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Full file access needed",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    text = "Grant \"All files access\" to move files.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            FilledTonalButton(
                onClick = onGrantClick,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Grant full file access" },
            ) {
                Text("Grant")
            }
        }
    }
}

@Composable
private fun ErrorContent(message: String, onRetry: () -> Unit) {
    EmptyState(
        title        = "Couldn't load suggestions",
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
            Button(
                onClick  = onRetry,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Retry loading suggestions" },
            ) { Text("Retry") }
        },
    )
}
