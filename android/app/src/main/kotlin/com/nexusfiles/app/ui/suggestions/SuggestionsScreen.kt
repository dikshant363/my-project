package com.nexusfiles.app.ui.suggestions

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuggestionsScreen(
    onBack: () -> Unit = {},
    viewModel: SuggestionsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val trustLevel by viewModel.aiTrustLevel.collectAsState()

    Scaffold(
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
                        onClick = viewModel::undoLastBatch,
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when (val state = uiState) {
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
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "All files are already well organized!",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.semantics {
                                contentDescription = "No suggestions available"
                            },
                        )
                    }
                }

                is SuggestionsUiState.Loaded -> {
                    LoadedContent(
                        state = state,
                        trustLevel = trustLevel,
                        onApprove = viewModel::approveSuggestion,
                        onReject = viewModel::rejectSuggestion,
                        onApproveAll = viewModel::approveAll,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Header card
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (trustLevel >= 1) {
                    SuggestionChip(
                        onClick = {},
                        label = { Text(if (trustLevel == 1) "AI Assistant active" else "AI Autopilot active") },
                        modifier = Modifier.semantics { contentDescription = "AI trust level indicator" },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "$pendingCount files to organize",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Button(
                        onClick = onApproveAll,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Approve all suggestions" },
                    ) {
                        Text("Approve All")
                    }
                }
            }
        }

        items(state.pending, key = { it.filePath }) { suggestion ->
            SuggestionItemWithSwipe(
                suggestion = suggestion,
                isApproved = suggestion.filePath in state.approvedIds,
                isRejected = suggestion.filePath in state.rejectedIds,
                onApprove = { onApprove(suggestion) },
                onReject = { onReject(suggestion) },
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
                        Color(0xFF43A047) else MaterialTheme.colorScheme.error,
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
    val confidence = (suggestion.confidence * 100).roundToInt()
    val chipColor = when {
        confidence >= 85 -> Color(0xFF43A047) // green
        confidence >= 60 -> Color(0xFFFFB300) // amber
        else -> MaterialTheme.colorScheme.error
    }

    val alpha = when {
        isApproved || isRejected -> 0.4f
        else -> 1f
    }

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = suggestion.fileName,
                    style = MaterialTheme.typography.bodyLarge,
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
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = suggestion.filePath,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = "-> ${suggestion.suggestedFolder}/${suggestion.suggestedName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
            if (isApproved) {
                Text(
                    text = "Approved",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF43A047),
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
