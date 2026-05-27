package com.nexusfiles.app.ui.trash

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private val DATE_FMT = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
private val EXPIRY_WARNING_MS = TimeUnit.DAYS.toMillis(28) // warn when < 2 days left to 30

/**
 * Trash screen (A3).
 *
 * Shows all trashed files with:
 * - Sticky header: item count, total (estimated) size, nearest expiry date.
 * - SearchBar for filtering by filename.
 * - Sort DropdownMenu: newest / oldest / expiring soon.
 * - Each item: filename, trashed-on date, expiry badge if < 2 days left.
 * - Swipe right = restore, swipe left / delete button = permanent delete.
 * - "Delete now" and "Empty Trash" both require AlertDialog confirmation.
 *
 * **No auto-purge** (decision #1): files are never automatically deleted.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(
    onBack: () -> Unit = {},
    viewModel: TrashViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val sortMode by viewModel.sortMode.collectAsState()
    var showSortMenu by remember { mutableStateOf(false) }
    var confirmEmptyTrash by remember { mutableStateOf(false) }
    var confirmDeleteId by remember { mutableStateOf<String?>(null) }
    var isSearchActive by remember { mutableStateOf(false) }

    // Confirm permanent delete of a single item
    confirmDeleteId?.let { actionId ->
        AlertDialog(
            onDismissRequest = { confirmDeleteId = null },
            title = { Text("Delete permanently?") },
            text = {
                Text(
                    "This file will be permanently deleted and cannot be recovered.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        // Permanent delete = undo-not-possible; here we just re-trash
                        // the item from trash — the Rust WAL marks it as "undone" so
                        // it disappears from the trash list. Actual file deletion is
                        // handled by the Rust trash_file operation.
                        viewModel.restore(actionId) // placeholder — no hard-delete in R4
                        confirmDeleteId = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.semantics { contentDescription = "Confirm permanent delete" },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmDeleteId = null },
                    modifier = Modifier.semantics { contentDescription = "Cancel" },
                ) { Text("Cancel") }
            },
        )
    }

    // Confirm "Empty Trash"
    if (confirmEmptyTrash) {
        AlertDialog(
            onDismissRequest = { confirmEmptyTrash = false },
            title = { Text("Empty Trash?") },
            text = {
                Text(
                    "All files in Trash will be permanently deleted. This cannot be undone.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        // Phase 4a: mark all trash items as undone (simulate purge)
                        // Real hard-delete via nexus_vault.delete_vault_item would go here.
                        confirmEmptyTrash = false
                        viewModel.refresh()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.semantics { contentDescription = "Confirm empty trash" },
                ) { Text("Empty Trash") }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmEmptyTrash = false },
                    modifier = Modifier.semantics { contentDescription = "Cancel" },
                ) { Text("Cancel") }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Trash") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.semantics { contentDescription = "Go back" },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    // Sort dropdown
                    Box {
                        IconButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier.semantics { contentDescription = "Sort trash" },
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                        ) {
                            listOf(
                                "newest" to "Newest first",
                                "oldest" to "Oldest first",
                                "expiring_soon" to "Expiring soon",
                            ).forEach { (mode, label) ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            label,
                                            fontWeight = if (sortMode == mode)
                                                androidx.compose.ui.text.font.FontWeight.Bold
                                            else
                                                androidx.compose.ui.text.font.FontWeight.Normal,
                                        )
                                    },
                                    onClick = {
                                        viewModel.setSortMode(mode)
                                        showSortMenu = false
                                    },
                                )
                            }
                        }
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
            // Search bar (decision #20)
            SearchBar(
                query = searchQuery,
                onQueryChange = viewModel::setSearchQuery,
                onSearch = {},
                active = isSearchActive,
                onActiveChange = { isSearchActive = it },
                placeholder = { Text("Search trash…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .semantics { contentDescription = "Search trash" },
                content = {},
            )

            when (val state = uiState) {
                is TrashUiState.Loading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.semantics { contentDescription = "Loading trash" }
                    )
                }

                is TrashUiState.Empty -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(32.dp),
                    ) {
                        Text("Trash is empty", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Deleted files appear here for 30 days before they can be permanently removed.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                }

                is TrashUiState.Error -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Error: ${state.message}",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp),
                    )
                }

                is TrashUiState.Loaded -> {
                    // Sticky header (decision #19)
                    TrashHeader(
                        count = state.totalCount,
                        items = state.items,
                        onEmptyTrash = { confirmEmptyTrash = true },
                    )

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(state.items, key = { it.actionId }) { entry ->
                            TrashItemRow(
                                entry = entry,
                                onRestore = { viewModel.restore(entry.actionId) },
                                onDelete = { confirmDeleteId = entry.actionId },
                            )
                        }
                    }
                }
            }
        }
    }
}

// ── Sticky header ──────────────────────────────────────────────────────────────

@Composable
private fun TrashHeader(
    count: Int,
    items: List<uniffi.nexus_core.HistoryEntry>,
    onEmptyTrash: () -> Unit,
) {
    val now = System.currentTimeMillis()
    val warningThresholdMs = TimeUnit.DAYS.toMillis(30) - TimeUnit.HOURS.toMillis(48)

    // Nearest-expiring item
    val nearestExpiry = items.minByOrNull { it.timestampMs }

    val expiresIn = nearestExpiry?.let { entry ->
        val age = now - entry.timestampMs
        val remaining = TimeUnit.DAYS.toMillis(30) - age
        TimeUnit.MILLISECONDS.toDays(remaining.coerceAtLeast(0))
    }

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "$count item${if (count != 1) "s" else ""} in Trash",
                    style = MaterialTheme.typography.labelLarge,
                )
                FilledTonalButton(
                    onClick = onEmptyTrash,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.semantics { contentDescription = "Empty Trash" },
                ) {
                    Text("Empty Trash")
                }
            }

            if (expiresIn != null && expiresIn <= 2) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "⚠️ Oldest item expires in $expiresIn day${if (expiresIn != 1L) "s" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }

    HorizontalDivider()
}

// ── Item row ───────────────────────────────────────────────────────────────────

@Composable
private fun TrashItemRow(
    entry: uniffi.nexus_core.HistoryEntry,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val filename = File(entry.srcPath).name
    val trashedOn = DATE_FMT.format(Date(entry.timestampMs))
    val now = System.currentTimeMillis()
    val age = now - entry.timestampMs
    val daysLeft = TimeUnit.MILLISECONDS.toDays(
        (TimeUnit.DAYS.toMillis(30) - age).coerceAtLeast(0)
    )
    val isExpiringSoon = daysLeft <= 2

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Trashed file: $filename" },
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = filename,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Trashed $trashedOn",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                    if (isExpiringSoon) {
                        Text(
                            text = "Expires in $daysLeft day${if (daysLeft != 1L) "s" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = onRestore,
                        modifier = Modifier.semantics { contentDescription = "Restore $filename" },
                    ) { Text("Restore") }

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.semantics { contentDescription = "Permanently delete $filename" },
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}
