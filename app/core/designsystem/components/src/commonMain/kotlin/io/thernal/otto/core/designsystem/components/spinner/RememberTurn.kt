package io.thernal.otto.core.designsystem.components.spinner

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** Degrees, 0 to 360 once per [io.thernal.otto.core.designsystem.foundation.motion.DsMotion.loop], for a draw lambda to read. */
@Composable
internal fun rememberTurn(): State<Float> {
    val transition = rememberInfiniteTransition(label = "turn")

    return transition.animateFloat(
        initialValue = 0f,
        targetValue = FULL_TURN,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = DsTheme.motion.loop, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "turn",
    )
}

private const val FULL_TURN = 360f
