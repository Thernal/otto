package io.thernal.otto.core.designsystem.components.worker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.Dp
import io.thernal.otto.core.designsystem.components.worker.preview.DsContextRingPreviewProvider
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * A donut showing how much of a context window is used: [fraction] (0 to 1) of it, clockwise from the top, over a
 * track. [contentDescription] is what a screen reader says ("Context 42%"), `null` where the number is beside it.
 */
@Composable
fun DsContextRing(
    fraction: Float,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = DsTheme.frame.glyphSmall,
) {
    val track = DsTheme.colors.background03
    val progress = DsTheme.colors.content02
    val share = DsTheme.frame.contextRingShare
    val swept = fraction.coerceIn(minimumValue = 0f, maximumValue = 1f) * FULL

    Box(
        modifier = modifier
            .size(size)
            .clearAndSetSemantics {
                if (contentDescription != null) {
                    role = Role.Image
                    this.contentDescription = contentDescription
                }
            }
            .drawBehind {
                val stroke = this.size.width * share
                val topLeft = Offset(x = stroke / 2, y = stroke / 2)
                val ring = Size(width = this.size.width - stroke, height = this.size.height - stroke)
                drawArc(
                    color = track,
                    startAngle = TOP,
                    sweepAngle = FULL,
                    useCenter = false,
                    topLeft = topLeft,
                    size = ring,
                    style = Stroke(width = stroke),
                )
                drawArc(
                    color = progress,
                    startAngle = TOP,
                    sweepAngle = swept,
                    useCenter = false,
                    topLeft = topLeft,
                    size = ring,
                    style = Stroke(width = stroke),
                )
            },
    )
}

private const val FULL = 360f
private const val TOP = -90f

@DsPreview
@Composable
private fun Preview(@PreviewParameter(DsContextRingPreviewProvider::class) fraction: Float) {
    Row(horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space12)) {
        DsContextRing(fraction = fraction, contentDescription = null)
        DsContextRing(fraction = fraction, contentDescription = null, size = DsTheme.frame.glyph)
    }
}
