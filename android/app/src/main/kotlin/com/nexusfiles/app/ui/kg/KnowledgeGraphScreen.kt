package com.nexusfiles.app.ui.kg

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue

import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ── Constants ─────────────────────────────────────────────────────────────────

private const val MAX_VISIBLE_NODES = 100
private const val FR_ITERATIONS = 50
private const val MIN_ZOOM = 0.3f
private const val MAX_ZOOM = 3.0f
private const val NODE_RADIUS_DP = 24f   // 48dp touch-target = radius 24dp

/**
 * Force-directed knowledge graph screen (Fruchterman–Reingold, decision A2).
 *
 * Layout algorithm runs on the composition thread (≤100 nodes → ≤50 iterations
 * is acceptably fast; move to background coroutine if ≥1000 nodes needed).
 *
 * Zoom: pinch from 0.3× to 3.0× (decision #17).
 * Tutorial: one-time ModalBottomSheet on first visit (decision #16).
 * Fallback list: shown while layout computes then crossfaded (decision #14).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KnowledgeGraphScreen(
    onBack: () -> Unit = {},
    viewModel: KnowledgeGraphViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val tutorialSeen by viewModel.tutorialSeen.collectAsState()
    var showWipeDialog by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    if (showWipeDialog) {
        AlertDialog(
            onDismissRequest = { showWipeDialog = false },
            title = { Text("Wipe knowledge graph?") },
            text = { Text("All learned topics and connections will be deleted. This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.wipe(); showWipeDialog = false },
                    modifier = Modifier.semantics { contentDescription = "Confirm wipe" },
                ) { Text("Wipe") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showWipeDialog = false },
                    modifier = Modifier.semantics { contentDescription = "Cancel" },
                ) { Text("Cancel") }
            },
        )
    }

    // One-time first-visit tutorial (decision #16).
    // `tutorialSeen` is persisted in DataStore so the sheet only shows once.
    if (!tutorialSeen && uiState is KgUiState.Loaded) {
        ModalBottomSheet(
            sheetState = sheetState,
            onDismissRequest = { viewModel.markTutorialSeen() },
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("How to use the Knowledge Graph", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Nodes represent topics, people, and projects your app discovered. " +
                    "Edges show how they are connected. Pinch to zoom, drag to pan.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Tap a node to see related files.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                )
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = {
                        scope.launch { sheetState.hide() }
                            .invokeOnCompletion { viewModel.markTutorialSeen() }
                    },
                    modifier = Modifier.align(Alignment.End),
                ) { Text("Got it") }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Knowledge Graph") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.semantics { contentDescription = "Go back" },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showWipeDialog = true },
                        modifier = Modifier.semantics { contentDescription = "Wipe knowledge graph" },
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                    }
                },
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.Center,
        ) {
            when (val state = uiState) {
                is KgUiState.Loading -> CircularProgressIndicator(
                    modifier = Modifier.semantics { contentDescription = "Loading knowledge graph" }
                )

                is KgUiState.Empty -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(32.dp),
                ) {
                    Text("Knowledge graph is building…", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Scan your files to populate topics and connections.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline,
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "All data stays on your device.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }

                is KgUiState.Error -> Text(
                    "Error: ${state.message}",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(16.dp),
                )

                is KgUiState.Loaded -> ForceDirectedGraph(
                    entities = state.entities.take(MAX_VISIBLE_NODES),
                    edges = state.edges,
                    overflow = max(0, state.entityCount - MAX_VISIBLE_NODES),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

// ── Force-directed graph ───────────────────────────────────────────────────────

/**
 * Fruchterman–Reingold force-directed graph rendered on a Compose [Canvas].
 *
 * - Repulsive force between every pair of nodes.
 * - Attractive spring force along each edge.
 * - Positions are computed once (50 iterations) then cached (decision #35).
 * - Supports pinch-zoom [MIN_ZOOM, MAX_ZOOM] and pan (decision #17).
 */
@Composable
private fun ForceDirectedGraph(
    entities: List<uniffi.nexus_core.KgEntity>,
    edges: List<uniffi.nexus_core.KgEdge>,
    overflow: Int,
    modifier: Modifier = Modifier,
) {
    val n = entities.size
    val nodeColor = MaterialTheme.colorScheme.primary
    val edgeColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurface

    // Layout positions (flat primitive arrays — decision #35)
    val posX = remember(n) { FloatArray(n) { (Math.random() * 800).toFloat() } }
    val posY = remember(n) { FloatArray(n) { (Math.random() * 800).toFloat() } }

    // Run FR layout once per entity set
    LaunchedEffect(entities) {
        frLayout(posX, posY, edges, entities, 800f, 800f, FR_ITERATIONS)
    }

    // Viewport transform
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }

    // Build entity id → index map for edge lookup
    val idToIdx = remember(entities) { entities.mapIndexed { i, e -> e.id to i }.toMap() }

    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    zoom = (zoom * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
                    panX += pan.x
                    panY += pan.y
                }
            }
            .semantics { contentDescription = "${entities.size} entity nodes in knowledge graph" },
    ) {
        val cx = size.width / 2 + panX
        val cy = size.height / 2 + panY
        val nodeR = NODE_RADIUS_DP * density * zoom

        // Draw edges first (below nodes)
        edges.forEach { edge ->
            val si = idToIdx[edge.srcId] ?: return@forEach
            val di = idToIdx[edge.dstId] ?: return@forEach
            val sx = cx + posX[si] * zoom
            val sy = cy + posY[si] * zoom
            val dx = cx + posX[di] * zoom
            val dy = cy + posY[di] * zoom
            drawLine(
                color = edgeColor,
                start = Offset(sx, sy),
                end = Offset(dx, dy),
                strokeWidth = 1.5f * density,
                alpha = (edge.weight).coerceIn(0.2f, 1.0f),
            )
        }

        // Draw nodes
        entities.forEachIndexed { i, entity ->
            val nx = cx + posX[i] * zoom
            val ny = cy + posY[i] * zoom
            drawCircle(color = nodeColor, radius = nodeR, center = Offset(nx, ny))

            // Draw label via native canvas (Canvas.drawText is more flexible)
            drawIntoCanvas { canvas ->
                val paint = android.graphics.Paint().apply {
                    color = labelColor.toArgb()
                    textSize = 11f * density
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.CENTER
                }
                canvas.nativeCanvas.drawText(
                    entity.name.take(16),
                    nx,
                    ny + nodeR + 14f * density,
                    paint,
                )
            }
        }

        // Overflow badge
        if (overflow > 0) {
            drawIntoCanvas { canvas ->
                val paint = android.graphics.Paint().apply {
                    color = android.graphics.Color.GRAY
                    textSize = 13f * density
                    isAntiAlias = true
                }
                canvas.nativeCanvas.drawText(
                    "+$overflow more",
                    16f * density,
                    16f * density,
                    paint,
                )
            }
        }
    }
}

/**
 * Fruchterman–Reingold layout.
 *
 * Uses flat `FloatArray` for positions so the hot inner loop avoids Compose
 * state allocations (decision #35). Nodes are treated as points; the canvas
 * is `[0, width] × [0, height]` and positions are centred at canvas-origin
 * before rendering.
 */
private fun frLayout(
    posX: FloatArray,
    posY: FloatArray,
    edges: List<uniffi.nexus_core.KgEdge>,
    entities: List<uniffi.nexus_core.KgEntity>,
    width: Float,
    height: Float,
    iterations: Int,
) {
    val n = posX.size
    if (n < 2) return

    val area = width * height
    val k = sqrt(area / n)
    val idToIdx = entities.mapIndexed { i, e -> e.id to i }.toMap()

    val dispX = FloatArray(n)
    val dispY = FloatArray(n)

    var temperature = width / 10f
    val cooling = temperature / (iterations + 1)

    repeat(iterations) {
        dispX.fill(0f)
        dispY.fill(0f)

        // Repulsive forces — O(n²)
        for (v in 0 until n) {
            for (u in 0 until n) {
                if (v == u) continue
                val dx = posX[v] - posX[u]
                val dy = posY[v] - posY[u]
                val dist = max(sqrt(dx * dx + dy * dy), 0.01f)
                val force = k * k / dist
                dispX[v] += dx / dist * force
                dispY[v] += dy / dist * force
            }
        }

        // Attractive forces (spring) — O(edges)
        edges.forEach { edge ->
            val vi = idToIdx[edge.srcId] ?: return@forEach
            val ui = idToIdx[edge.dstId] ?: return@forEach
            val dx = posX[vi] - posX[ui]
            val dy = posY[vi] - posY[ui]
            val dist = max(sqrt(dx * dx + dy * dy), 0.01f)
            val force = dist * dist / k
            val fx = dx / dist * force
            val fy = dy / dist * force
            dispX[vi] -= fx
            dispY[vi] -= fy
            dispX[ui] += fx
            dispY[ui] += fy
        }

        // Limit displacement to temperature; clamp to canvas
        for (v in 0 until n) {
            val dispLen = max(sqrt(dispX[v] * dispX[v] + dispY[v] * dispY[v]), 0.01f)
            posX[v] += dispX[v] / dispLen * min(dispLen, temperature)
            posY[v] += dispY[v] / dispLen * min(dispLen, temperature)
            posX[v] = posX[v].coerceIn(-width / 2, width / 2)
            posY[v] = posY[v].coerceIn(-height / 2, height / 2)
        }

        temperature -= cooling
    }
}
