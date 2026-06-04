package com.nexusfiles.app.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Rhythm tokens used across every screen so padding/gap values aren't a free-for-all.
 *
 * Most usage is direct (`Spacing.lg`), but `LocalSpacing` exists for composables
 * that want to override (e.g. a tight Settings list could provide a slightly
 * denser scope of values).
 */
data class Spacing(
    val xs:   Dp = 4.dp,
    val sm:   Dp = 8.dp,
    val md:   Dp = 12.dp,
    val lg:   Dp = 16.dp,
    val xl:   Dp = 24.dp,
    val xxl:  Dp = 32.dp,
    val xxxl: Dp = 48.dp,
) {
    companion object Defaults {
        val xs   = 4.dp
        val sm   = 8.dp
        val md   = 12.dp
        val lg   = 16.dp
        val xl   = 24.dp
        val xxl  = 32.dp
        val xxxl = 48.dp
    }
}

val DefaultSpacing = Spacing()
val LocalSpacing = compositionLocalOf { DefaultSpacing }
