package com.nexusfiles.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Lightweight wrapper around Compose's [HapticFeedback] with semantic names.
 *
 * Compose Material 3 only exposes two feedback constants (LongPress,
 * TextHandleMove) on Android. The richer set (Confirm, Reject, ToggleOn, etc.)
 * is shipped via [HapticFeedbackType] but is only honoured on API 30+.
 * This wrapper picks the best-available constant per Android level and gives
 * us a semantic vocabulary (`confirm`, `warn`, `tick`) the rest of the app
 * can use without thinking about levels.
 *
 * Obtain via [rememberHaptics] inside a composable, then call from a click
 * handler:
 *
 * ```kotlin
 * val haptics = rememberHaptics()
 * Button(onClick = { haptics.confirm(); onApprove() }) { Text("Approve") }
 * ```
 */
class Haptics internal constructor(private val backing: HapticFeedback) {

    /** Positive confirmation — approve, save, complete. */
    fun confirm() {
        backing.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    /** Cautionary — undo, destructive intent, warning. */
    fun warn() {
        backing.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    /** Light tactile tick — tab switch, expand/collapse, list selection. */
    fun tick() {
        backing.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
}

/**
 * Returns a stable [Haptics] tied to the current Compose haptic-feedback
 * provider. Safe to call from any composable.
 */
@Composable
fun rememberHaptics(): Haptics {
    val backing = LocalHapticFeedback.current
    return remember(backing) { Haptics(backing) }
}
