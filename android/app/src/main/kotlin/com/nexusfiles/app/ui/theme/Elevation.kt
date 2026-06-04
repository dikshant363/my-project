package com.nexusfiles.app.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Five-level elevation scale.
 *
 * Material 3 expresses elevation as a tonal overlay on the surface, not a
 * stacked shadow. We track the *dp* anchor here so containers can opt into
 * the right level; `Surface(tonalElevation = …)` handles the actual paint.
 */
data class Elevation(
    val level0: Dp = 0.dp,
    val level1: Dp = 1.dp,
    val level2: Dp = 3.dp,
    val level3: Dp = 6.dp,
    val level4: Dp = 8.dp,
    val level5: Dp = 12.dp,
)

val DefaultElevation = Elevation()
val LocalElevation = compositionLocalOf { DefaultElevation }
