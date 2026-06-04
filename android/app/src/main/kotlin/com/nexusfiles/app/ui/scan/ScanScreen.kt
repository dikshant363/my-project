package com.nexusfiles.app.ui.scan

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import com.nexusfiles.app.ui.common.AnimatedCounter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import kotlin.math.roundToInt
import kotlin.random.Random

// Confetti colors — festive but not random each recompose (seeded per particle).
private val confettiColors = listOf(
    Color(0xFFE53935), // red
    Color(0xFF8E24AA), // purple
    Color(0xFF1E88E5), // blue
    Color(0xFF00ACC1), // cyan
    Color(0xFF43A047), // green
    Color(0xFFFDD835), // yellow
    Color(0xFFFF7043), // orange
)

private const val CONFETTI_COUNT = 30

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    onBack: () -> Unit = {},
    onSuggestionsReady: () -> Unit = {},
    viewModel: ScanViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    // Auto-start scan when screen is first shown.
    LaunchedEffect(Unit) {
        viewModel.startScan()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Scanning") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.semantics { contentDescription = "Go back" },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.Center,
        ) {
            when (val state = uiState) {
                is ScanUiState.Idle, is ScanUiState.Scanning -> ScanningContent()
                is ScanUiState.Done -> DoneContent(
                    count = state.count,
                    onReviewClick = onSuggestionsReady,
                )
                is ScanUiState.Error -> ErrorContent(message = state.message)
            }
        }
    }
}

@Composable
private fun ScanningContent() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.semantics {
                contentDescription = "Scanning files, please wait"
            },
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Scanning your files...",
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun DoneContent(count: Int, onReviewClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val hasTriggedHaptic = remember { mutableStateOf(false) }

    // Haptic on first render of done state.
    LaunchedEffect(Unit) {
        if (!hasTriggedHaptic.value) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            hasTriggedHaptic.value = true
        }
    }

    // Confetti particles: each has a fixed random seed so positions are stable.
    val particles = remember {
        List(CONFETTI_COUNT) { i ->
            val rng = Random(i)
            ConfettiParticle(
                x = rng.nextFloat(),
                color = confettiColors[i % confettiColors.size],
                speed = 0.3f + rng.nextFloat() * 0.7f,
                size = 4f + rng.nextFloat() * 8f,
            )
        }
    }

    // Continuous fall animation (0 -> 1, then loops).
    val fallProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            fallProgress.snapTo(0f)
            fallProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 2500, easing = LinearEasing),
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Confetti canvas behind text.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val progress = fallProgress.value
            for (particle in particles) {
                val cx = particle.x * size.width
                val cy = ((progress * particle.speed + particle.x) % 1f) * size.height
                drawCircle(
                    color = particle.color,
                    radius = particle.size,
                    center = Offset(cx, cy),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AnimatedCounter(
                value = count,
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "files found",
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(modifier = Modifier.height(32.dp))
            Button(
                onClick = onReviewClick,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Review AI suggestions" },
            ) {
                Text("Review Suggestions ->")
            }
        }
    }
}

@Composable
private fun ErrorContent(message: String) {
    Text(
        text = "Error: $message",
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { contentDescription = "Scan error: $message" },
    )
}

// ---------------------------------------------------------------------------
// Data holder for a confetti particle.
// ---------------------------------------------------------------------------

private data class ConfettiParticle(
    val x: Float,      // horizontal position [0..1]
    val color: Color,
    val speed: Float,  // relative fall speed
    val size: Float,   // radius in px
)
