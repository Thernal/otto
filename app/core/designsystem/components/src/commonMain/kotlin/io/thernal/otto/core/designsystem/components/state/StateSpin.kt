package io.thernal.otto.core.designsystem.components.state

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import io.thernal.otto.core.designsystem.components.spinner.rememberTurn
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The mark of an agent at work: a faint track and a half arc on it that turns once per loop — still, it reads as a
 * progress ring, never as a letter or a blob.
 */
@Composable
internal fun StateSpin(
    color: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val turn = rememberTurn()
    val thickness = DsTheme.frame.ringStroke

    Box(
        modifier = modifier
            .size(size)
            .drawBehind {
                val stroke = thickness.toPx()
                val inset = Offset(x = stroke / 2, y = stroke / 2)
                val ring = Size(width = this.size.width - stroke, height = this.size.height - stroke)
                drawArc(
                    color = color.copy(alpha = TRACK_ALPHA),
                    startAngle = 0f,
                    sweepAngle = FULL_TURN,
                    useCenter = false,
                    topLeft = inset,
                    size = ring,
                    style = Stroke(width = stroke),
                )
                rotate(degrees = turn.value) {
                    drawArc(
                        color = color,
                        startAngle = START,
                        sweepAngle = SWEEP,
                        useCenter = false,
                        topLeft = inset,
                        size = ring,
                        style = Stroke(width = stroke),
                    )
                }
            },
    )
}

private const val TRACK_ALPHA = 0.28f
private const val FULL_TURN = 360f
private const val START = -135f
private const val SWEEP = 180f
