package io.thernal.otto.core.designsystem.components.spinner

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
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** A busy key's mark: a ring of which one quarter is missing, turning once per loop. It describes nothing: the key does. */
@Composable
internal fun DsSpinner(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = DsTheme.size.iconMd,
) {
    val turn = rememberTurn()
    val thickness = DsTheme.frame.ringStroke

    Box(
        modifier = modifier
            .size(size)
            .drawBehind {
                val stroke = thickness.toPx()
                rotate(degrees = turn.value) {
                    drawArc(
                        color = color,
                        startAngle = START,
                        sweepAngle = SWEEP,
                        useCenter = false,
                        topLeft = Offset(x = stroke / 2, y = stroke / 2),
                        size = Size(width = this.size.width - stroke, height = this.size.height - stroke),
                        style = Stroke(width = stroke),
                    )
                }
            },
    )
}

private const val START = -90f
private const val SWEEP = 270f

@DsPreview
@Composable
private fun Preview() {
    DsSpinner(color = DsTheme.colors.content01)
}
