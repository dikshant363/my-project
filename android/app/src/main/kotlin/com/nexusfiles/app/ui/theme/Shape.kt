package com.nexusfiles.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Three-tier shape system tuned for Material 3 Expressive feel:
 *
 *  - **8.dp** (small)      — chips, badges, small buttons. Visually anchored.
 *  - **16.dp** (medium)    — default card / list-item / bottom-sheet header. The workhorse.
 *  - **28.dp** (large)     — hero stat card, FAB, modal bottom sheet. Generous, soft.
 *
 * Material 3 maps these to its own role names; we override the three the app
 * uses most. Everything else (`extraSmall`, `extraLarge`) inherits from M3.
 */
val Shapes = Shapes(
    small      = RoundedCornerShape(8.dp),
    medium     = RoundedCornerShape(16.dp),
    large      = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)
