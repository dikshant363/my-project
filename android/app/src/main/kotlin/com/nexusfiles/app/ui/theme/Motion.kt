package com.nexusfiles.app.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Motion tokens — three spring "feels" used across the app.
 *
 *  - **standard**   — workhorse spring (~300ms feel). Damped, no overshoot.
 *  - **emphasized** — for celebrations and hero moments (~400ms feel). Bouncy.
 *  - **gentle**     — calm fade / size changes when no character is wanted.
 *
 * Tokens are stored as raw `(damping, stiffness)` pairs (not pre-built
 * `AnimationSpec<Float>`) so the same feel can be applied to any animatable
 * type — Color, Dp, Float, Int, IntSize, Offset — via the generic builders
 * [motionStandard], [motionEmphasized], [motionGentle].
 *
 * Reduce-motion: builders read [isReduceMotion] and collapse to [snap] when
 * the user has set Animator duration scale to 0 in Developer Options, which
 * is the system-level "remove animations" signal on Android 10+.
 */
data class Motion(
    val standardDamping:   Float = 0.85f,
    val standardStiffness: Float = Spring.StiffnessMedium,
    val emphasizedDamping:   Float = 0.65f,
    val emphasizedStiffness: Float = Spring.StiffnessMediumLow,
    val gentleDamping:   Float = 1.0f,
    val gentleStiffness: Float = Spring.StiffnessLow,
)

val DefaultMotion = Motion()
val LocalMotion = compositionLocalOf { DefaultMotion }

/**
 * Returns `true` when the user has disabled system animations via Developer
 * Options ("Animator duration scale" → "Animation off") or has set the
 * scale to 0 via `Settings.Global`. This is the most reliable accessibility
 * signal Android exposes pre-API 33; on API 33+ a dedicated
 * `Settings.Global.REMOVE_ANIMATIONS` exists but we already cover that case
 * here since the scale also goes to 0 when that toggle is on.
 *
 * Cached per [LocalContext.current] so it is a single Global read per session.
 */
@Composable
fun isReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}

// ---------------------------------------------------------------------------
// Generic spec builders. Each returns an [AnimationSpec] specialised for `T`,
// so callers can write:
//
//     val color by animateColorAsState(target, animationSpec = motionStandard())
//     val dp    by animateDpAsState(target,    animationSpec = motionStandard())
//     val float by animateFloatAsState(target, animationSpec = motionStandard())
//
// Without these, the prior `AnimationSpec<Float>` constraint forced every
// non-Float animation to bypass the token system.
// ---------------------------------------------------------------------------

/** Standard spring (~300ms, damped). Workhorse for most state transitions. */
@Composable
fun <T> motionStandard(): FiniteAnimationSpec<T> {
    if (isReduceMotion()) return snap()
    val m = LocalMotion.current
    return spring(dampingRatio = m.standardDamping, stiffness = m.standardStiffness)
}

/** Emphasized spring (~400ms, bouncy). Celebrations and hero moments. */
@Composable
fun <T> motionEmphasized(): FiniteAnimationSpec<T> {
    if (isReduceMotion()) return snap()
    val m = LocalMotion.current
    return spring(dampingRatio = m.emphasizedDamping, stiffness = m.emphasizedStiffness)
}

/** Gentle spring (no bounce). Calm fades / size changes / non-character motion. */
@Composable
fun <T> motionGentle(): FiniteAnimationSpec<T> {
    if (isReduceMotion()) return snap()
    val m = LocalMotion.current
    return spring(dampingRatio = m.gentleDamping, stiffness = m.gentleStiffness)
}

/**
 * Back-compat shim: returns either the requested motion spec for `Float`,
 * or a [snap] when the device has reduce-motion enabled. New callers should
 * prefer the typed [motionStandard] / [motionEmphasized] / [motionGentle]
 * builders instead.
 */
@Composable
fun rememberMotionSpec(
    select: (Motion) -> Pair<Float, Float>,
): AnimationSpec<Float> {
    if (isReduceMotion()) return snap()
    val m = LocalMotion.current
    val (damping, stiffness) = select(m)
    return spring(dampingRatio = damping, stiffness = stiffness)
}
