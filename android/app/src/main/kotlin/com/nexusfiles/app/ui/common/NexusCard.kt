package com.nexusfiles.app.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nexusfiles.app.ui.theme.LocalElevation
import com.nexusfiles.app.ui.theme.NexusIndigo
import com.nexusfiles.app.ui.theme.Spacing

/**
 * Card tone — picks the surface tier, corner radius, padding, and elevation.
 *
 *  - [Default]: workhorse — surface, medium corner, level2 tonal elevation.
 *  - [Hero]:    large stat / storage ring — surfaceContainerHigh, large corner,
 *               level3 tonal elevation, **plus an indigo-tinted soft shadow**
 *               that gives premium hero cards their colored "glow" on dark
 *               surfaces (the M3 tonal-overlay model alone cannot produce this).
 *  - [Stat]:    small metric — surfaceContainerLow, medium corner, level1.
 *  - [Compact]: row inside a denser list — surfaceVariant, small corner, no elev.
 */
enum class CardTone { Default, Hero, Stat, Compact }

/**
 * Unified card surface for the Nexus UI.
 *
 * Reads all tokens from the design system instead of hardcoding dp values, so
 * a global change to `MaterialTheme.shapes` / `LocalElevation` / [Spacing]
 * automatically propagates to every card on every screen.
 */
@Composable
fun NexusCard(
    modifier: Modifier = Modifier,
    tone: CardTone = CardTone.Default,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val container: Color = when (tone) {
        CardTone.Default -> MaterialTheme.colorScheme.surface
        CardTone.Hero    -> MaterialTheme.colorScheme.surfaceContainerHigh
        CardTone.Stat    -> MaterialTheme.colorScheme.surfaceContainerLow
        CardTone.Compact -> MaterialTheme.colorScheme.surfaceVariant
    }
    val shape = when (tone) {
        CardTone.Default -> MaterialTheme.shapes.medium  // 16.dp
        CardTone.Hero    -> MaterialTheme.shapes.large   // 28.dp
        CardTone.Stat    -> MaterialTheme.shapes.medium  // 16.dp
        CardTone.Compact -> RoundedCornerShape(12.dp)    // sits between small (8) and medium (16)
    }
    val elev = LocalElevation.current
    val tonalElevation = when (tone) {
        CardTone.Default -> elev.level2
        CardTone.Hero    -> elev.level3
        CardTone.Stat    -> elev.level1
        CardTone.Compact -> elev.level0
    }
    val innerPadding = when (tone) {
        CardTone.Default -> Spacing.lg   // 16.dp
        CardTone.Hero    -> Spacing.xl   // 24.dp — more breathing room around hero content
        CardTone.Stat    -> Spacing.md   // 12.dp
        CardTone.Compact -> Spacing.md   // 12.dp — same density as Stat; differentiated by surface color
    }

    // Colored shadow: only Hero gets the indigo-tinted soft glow. Other tones
    // rely on tonal elevation alone (more consistent with M3 default cards).
    val shadowElevation = if (tone == CardTone.Hero) elev.level2 else 0.dp
    val shadowSpotColor =
        if (tone == CardTone.Hero) NexusIndigo.copy(alpha = 0.30f) else Color.Transparent

    val baseMod = modifier
        .fillMaxWidth()
        .let { if (onClick != null) it.heightIn(min = 48.dp).clickable(onClick = onClick) else it }
        .let {
            if (tone == CardTone.Hero) {
                it.shadow(
                    elevation     = shadowElevation,
                    shape         = shape,
                    spotColor     = shadowSpotColor,
                    ambientColor  = Color.Transparent,
                )
            } else it
        }

    Surface(
        modifier        = baseMod,
        shape           = shape,
        color           = container,
        tonalElevation  = tonalElevation,
        shadowElevation = 0.dp, // shadow is applied above via Modifier.shadow for Hero; never via Surface
    ) {
        Box(modifier = Modifier.padding(innerPadding)) {
            content()
        }
    }
}
