package io.thernal.otto.core.designsystem.components.computerline

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadWeight
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.color.loadHeavy
import io.thernal.otto.core.designsystem.foundation.color.loadLight
import io.thernal.otto.core.designsystem.foundation.color.loadNormal
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** The load drawn as a ring: a segment per holder by its points, a small gap between, the free part the track. */
@Composable
internal fun LoadRing(
    load: DsComputerLoad,
    side: Dp,
    stroke: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography

    Box(
        modifier = modifier
            .size(side)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(side)) {
            val width = stroke.toPx()
            val arc = Size(width = size.width - width, height = size.height - width)
            val corner = Offset(x = width / 2, y = width / 2)
            drawCircle(color = colors.border01, radius = (size.width - width) / 2, style = Stroke(width = width))
            val total = maxOf(load.budget, load.segments.sumOf { segment -> segment.points })
            if (total <= 0) {
                return@Canvas
            }
            var at = 0
            load.segments.filter { segment -> segment.points > 0 }.forEach { segment ->
                val from = at * FULL_TURN / total
                at += segment.points
                val to = at * FULL_TURN / total
                val sweep = to - from - GAP_DEGREES * 2
                if (sweep > 0f) {
                    drawArc(
                        color = when (segment.weight) {
                            DsLoadWeight.Light -> colors.loadLight
                            DsLoadWeight.Normal -> colors.loadNormal
                            DsLoadWeight.Heavy -> colors.loadHeavy
                        },
                        startAngle = START_DEGREES + from + GAP_DEGREES,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = corner,
                        size = arc,
                        style = Stroke(width = width),
                    )
                }
            }
        }
        DsText(
            text = load.used.toString(),
            style = typography.caption.copy(fontWeight = typography.weights.medium),
            color = colors.content01,
            maxLines = 1,
        )
    }
}

private const val FULL_TURN = 360f
private const val GAP_DEGREES = 3f
private const val START_DEGREES = -90f
