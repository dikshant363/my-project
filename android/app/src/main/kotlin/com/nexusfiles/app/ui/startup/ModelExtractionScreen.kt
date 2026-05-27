package com.nexusfiles.app.ui.startup

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

/**
 * Shown on first launch while bundled AI models are being extracted from
 * assets to app-private storage. Disappears once extraction is complete.
 */
@Composable
fun ModelExtractionScreen(
    onComplete: () -> Unit,
    viewModel: ModelExtractionViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(state) {
        if (state is ModelExtractionState.Done) {
            onComplete()
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(48.dp),
        ) {
            Icon(
                Icons.Default.SmartToy,
                contentDescription = null,
                modifier = Modifier.size(72.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(24.dp))
            Text(
                "Nexus Files",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Your files, finally understood.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.outline,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(40.dp))

            when (val s = state) {
                is ModelExtractionState.Extracting -> {
                    val progress by animateFloatAsState(
                        targetValue = s.fraction,
                        label = "extractionProgress",
                    )
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics {
                                contentDescription = "Preparing AI: ${(s.fraction * 100).toInt()}%"
                            },
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Preparing AI models… ${(s.fraction * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        s.currentFile,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        textAlign = TextAlign.Center,
                    )
                }
                is ModelExtractionState.AlreadyExtracted,
                is ModelExtractionState.Done -> {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(40.dp)
                            .semantics { contentDescription = "Starting app" },
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Starting…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
                is ModelExtractionState.Idle -> {
                    CircularProgressIndicator(modifier = Modifier.size(40.dp))
                }
            }

            Spacer(Modifier.height(32.dp))
            Text(
                "All AI runs on your device — no network required.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
                textAlign = TextAlign.Center,
            )
        }
    }
}
