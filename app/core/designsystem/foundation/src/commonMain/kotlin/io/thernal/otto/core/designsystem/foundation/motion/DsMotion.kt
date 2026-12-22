package io.thernal.otto.core.designsystem.foundation.motion

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Immutable

/**
 * Durations in milliseconds. [loop] is one turn of a working ring or a busy spinner. [sweep] is one pass of the scanner's line, across the view or back; [confirm] is how long
 * a key shows that it did its work (a tick after a copy) before it turns back.
 *
 * [spatial] and [effects] are Material Expressive's default springs — spatial (position, size, shape) bounces a
 * little, effects (colour, alpha) never overshoots — for a value that moves by physics, not by duration.
 *
 * Material 3's motion for what comes and goes: [enter] with [enterEase] (emphasized decelerate) as it arrives,
 * [exit] with [exitEase] (emphasized accelerate) as it leaves. A fade through — one screen for a peer — fades the
 * old one out over [fadeOut], then the new one in over [fadeIn], growing from [fadeThroughScale].
 */
@Immutable
data class DsMotion(
    val press: Int = 80,
    val sweep: Int = 2400,
    val confirm: Int = 1500,
    val loop: Int = 1100,
    val ease: Easing = CubicBezierEasing(a = 0.2f, b = 0.8f, c = 0.2f, d = 1f),
    val enter: Int = 250,
    val exit: Int = 200,
    val enterEase: Easing = CubicBezierEasing(a = 0.05f, b = 0.7f, c = 0.1f, d = 1f),
    val exitEase: Easing = CubicBezierEasing(a = 0.3f, b = 0f, c = 0.8f, d = 0.15f),
    val fadeOut: Int = 90,
    val fadeIn: Int = 210,
    val fadeThroughScale: Float = 0.92f,
    val spatial: FiniteAnimationSpec<Float> = spring(dampingRatio = 0.8f, stiffness = 380f),
    val effects: FiniteAnimationSpec<Float> = spring(dampingRatio = 1f, stiffness = 1600f),
)
