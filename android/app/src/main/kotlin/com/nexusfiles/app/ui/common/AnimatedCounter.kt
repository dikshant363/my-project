package com.nexusfiles.app.ui.common

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.nexusfiles.app.ui.theme.isReduceMotion
import com.nexusfiles.app.ui.theme.motionStandard

/**
 * An integer counter that rolls up to its target value using the standard
 * motion token.
 *
 * Wires into [motionStandard] so the rollup speed lives in the design system,
 * and into [isReduceMotion] so the counter snaps directly to the target when
 * the user has system animations disabled.
 *
 * Used by HomeScreen for the file count under the storage ring and by
 * ScanScreen for the running file count during a scan.
 */
@Composable
fun AnimatedCounter(
    value: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) {
    val displayed by animateIntAsState(
        targetValue   = value,
        animationSpec = motionStandard(),
        label         = "counter",
    )
    // Even with motionStandard returning snap() under reduce-motion, prefer
    // the exact target value to avoid a flicker on the very first composition.
    val rendered = if (isReduceMotion()) value else displayed
    Text(
        text     = rendered.toString(),
        style    = style,
        color    = color,
        modifier = modifier,
    )
}
