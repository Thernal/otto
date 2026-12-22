package io.thernal.otto.core.designsystem.components.bubble

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlin.math.PI
import kotlin.math.sin

/**
 * The other side is writing: three dots that rise in turn on a small pill, where its next message will stand.
 * [description] is what a screen reader says as it appears.
 */
@Composable
fun DsTypingDots(
    description: String,
    modifier: Modifier = Modifier,
) {
    val colors = DsTheme.colors
    val transition = rememberInfiniteTransition(label = "typing")
    val phase = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = DsTheme.motion.loop, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "typing",
    )

    Row(
        modifier = modifier
            .clip(DsTheme.rounding.radiusPill)
            .background(colors.background03)
            .semantics {
                contentDescription = description
                liveRegion = LiveRegionMode.Polite
            }
            .padding(horizontal = DsTheme.space.space12, vertical = DsTheme.space.space10),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(DOTS) { index ->
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        val lift = lift(phase = phase.value, index = index)
                        translationY = -lift * LIFT.toPx()
                        alpha = REST_ALPHA + (1f - REST_ALPHA) * lift
                    }
                    .size(DOT)
                    .background(color = colors.content02, shape = CircleShape),
            )
        }
    }
}

/** 0 at rest, 1 at the top: dot [index] rises and falls in the first half of its own share of the cycle. */
private fun lift(
    phase: Float,
    index: Int,
): Float {
    val local = (phase - index * STAGGER + 1f) % 1f
    return if (local < RISE) {
        sin(local / RISE * PI.toFloat())
    } else {
        0f
    }
}

private const val DOTS = 3
private val DOT = 6.dp
private val LIFT = 3.dp
private const val STAGGER = 0.18f
private const val RISE = 0.5f
private const val REST_ALPHA = 0.45f

@DsPreview
@Composable
private fun Preview() {
    DsTypingDots(description = "Otto is typing")
}
