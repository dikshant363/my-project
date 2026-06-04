package com.nexusfiles.app.ui.search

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nexusfiles.app.ui.common.AnimatedCounter
import com.nexusfiles.app.ui.common.EmptyState
import com.nexusfiles.app.ui.common.FileCard
import com.nexusfiles.app.ui.theme.NexusIndigo
import com.nexusfiles.app.ui.theme.Spacing
import com.nexusfiles.app.ui.theme.categoryColor
import com.nexusfiles.app.ui.theme.motionGentle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CATEGORY_FILTERS = listOf("All", "Images", "Videos", "Audio", "Documents", "Archives", "Other")
private val SORT_LABELS = listOf(SortOrder.Name to "Name", SortOrder.Date to "Date", SortOrder.Size to "Size")

/** Sealed result-state for the search screen's content area. */
private sealed interface SearchContentState {
    /** Empty query — show idle "search your files" prompt. */
    data object Idle : SearchContentState

    /** Query has text but no matches — show no-results message. */
    data class NoResults(val query: String) : SearchContentState

    /** Has results to render. */
    data class HasResults(val count: Int) : SearchContentState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onBack: () -> Unit = {},
    onVaultSeal: ((filePath: String) -> Unit)? = null,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val query by viewModel.query.collectAsState()
    val categoryFilter by viewModel.categoryFilter.collectAsState()
    val sortOrder by viewModel.sortOrder.collectAsState()
    val results by viewModel.results.collectAsState()

    var selectedFile by remember { mutableStateOf<uniffi.nexus_core.ClassifiedFile?>(null) }
    var isSearchActive by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState()

    val contentState: SearchContentState = when {
        query.isBlank()       -> SearchContentState.Idle
        results.isEmpty()     -> SearchContentState.NoResults(query)
        else                  -> SearchContentState.HasResults(results.size)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Search") },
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
                .padding(padding),
        ) {
            // Search bar
            SearchBar(
                inputField = {
                    SearchBarDefaults.InputField(
                        query = query,
                        onQueryChange = viewModel::setQuery,
                        onSearch = { isSearchActive = false },
                        expanded = isSearchActive,
                        onExpandedChange = { isSearchActive = it },
                        placeholder = { Text("Search files…") },
                    )
                },
                expanded = isSearchActive,
                onExpandedChange = { isSearchActive = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg)
                    .semantics { contentDescription = "Search files" },
            ) {
                // Inline suggestions could go here — left empty for Phase 1.
            }

            // Category filter chips — selected chip is tinted by its category color
            // so the active filter visually anchors to its category brand tint.
            LazyRow(
                contentPadding        = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                items(CATEGORY_FILTERS) { cat ->
                    val isSelected = if (cat == "All") categoryFilter == null else categoryFilter == cat
                    // "All" gets the brand indigo tint; categories get their own.
                    val tint = if (cat == "All") NexusIndigo else categoryColor(cat)
                    FilterChip(
                        selected = isSelected,
                        onClick  = { viewModel.setCategoryFilter(if (cat == "All") null else cat) },
                        label    = { Text(cat) },
                        colors   = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = tint.copy(alpha = 0.18f),
                            selectedLabelColor     = tint,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Filter by $cat" },
                    )
                }
            }

            // Sort order chips
            Row(
                modifier              = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment     = Alignment.CenterVertically,
            ) {
                Text("Sort:", style = MaterialTheme.typography.labelMedium)
                for ((order, label) in SORT_LABELS) {
                    FilterChip(
                        selected = sortOrder == order,
                        onClick  = { viewModel.setSortOrder(order) },
                        label    = { Text(label) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Sort by $label" },
                    )
                }
            }

            // Result count chip — only when we have results. Animates the integer.
            if (contentState is SearchContentState.HasResults) {
                Row(
                    modifier          = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnimatedCounter(
                        value = contentState.count,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text  = " results",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Crossfade between Idle / NoResults / HasResults so empty↔non-empty
            // transitions don't snap. Spec hoisted out of the transitionSpec
            // lambda because that lambda is not @Composable.
            val crossfadeSpec = motionGentle<Float>()
            AnimatedContent(
                targetState    = contentState,
                transitionSpec = { fadeIn(crossfadeSpec) togetherWith fadeOut(crossfadeSpec) },
                label          = "searchState",
                contentKey     = { it::class },
                modifier       = Modifier.fillMaxSize(),
            ) { state ->
                when (state) {
                    is SearchContentState.Idle      -> IdleSearchState()
                    is SearchContentState.NoResults -> NoResultsState(query = state.query)
                    is SearchContentState.HasResults -> {
                        LazyColumn(
                            contentPadding      = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                            modifier            = Modifier.fillMaxSize(),
                        ) {
                            items(results, key = { it.path }) { file ->
                                FileCard(
                                    file        = file,
                                    onClick     = { selectedFile = file },
                                    onVaultSeal = onVaultSeal,
                                    modifier    = Modifier.semantics(mergeDescendants = true) {
                                        contentDescription = "Tap to view details for ${file.name}"
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Detail bottom sheet
        val file = selectedFile
        if (file != null) {
            ModalBottomSheet(
                onDismissRequest = { selectedFile = null },
                sheetState       = sheetState,
            ) {
                FileDetailSheet(file = file)
            }
        }
    }
}

@Composable
private fun IdleSearchState() {
    EmptyState(
        title        = "Search your files",
        body         = "Find anything by name, type, or content. Try \"invoice 2024\" or \"vacation photos\".",
        illustration = {
            Box(
                modifier         = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(NexusIndigo.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector        = Icons.Filled.Search,
                    contentDescription = null,
                    modifier           = Modifier.size(32.dp),
                    tint               = NexusIndigo,
                )
            }
        },
    )
}

@Composable
private fun NoResultsState(query: String) {
    EmptyState(
        title        = "No results for \"$query\"",
        body         = "Try a different query, broaden your category filter, or check spelling.",
        illustration = {
            Box(
                modifier         = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector        = Icons.Filled.SearchOff,
                    contentDescription = null,
                    modifier           = Modifier.size(32.dp),
                    tint               = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

@Composable
private fun FileDetailSheet(file: uniffi.nexus_core.ClassifiedFile) {
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    Column(
        modifier            = Modifier
            .fillMaxWidth()
            .padding(Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(text = file.name, style = MaterialTheme.typography.headlineSmall)
        DetailRow("Path", file.path)
        DetailRow("Size", formatBytes(file.sizeBytes.toLong()))
        DetailRow("Category", file.category + (file.subcategory?.let { " / $it" } ?: ""))
        DetailRow("Modified", dateFormat.format(Date(file.modifiedMs)))
        DetailRow("Suggested folder", file.suggestedFolder)
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier              = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text  = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text     = value,
            style    = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> "%.1f GB".format(bytes / 1_073_741_824.0)
    bytes >= 1_048_576L     -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1_024L         -> "%.1f KB".format(bytes / 1_024.0)
    else                    -> "$bytes B"
}
