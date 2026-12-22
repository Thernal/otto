package io.thernal.otto.core.designsystem.components.loadmeter

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.LayoutDirection
import io.thernal.otto.core.designsystem.components.loadmeter.preview.DsLoadMeterPreview
import io.thernal.otto.core.designsystem.components.loadmeter.preview.DsLoadMeterPreviewProvider
import io.thernal.otto.core.designsystem.foundation.color.loadHeavy
import io.thernal.otto.core.designsystem.foundation.color.loadLight
import io.thernal.otto.core.designsystem.foundation.color.loadNormal
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.ImmutableList

/**
 * The load budget drawn: each holder's [segments] as long as its points, in its weight's hue, and the free part of the
 * [budget] as the track. Over the budget the bar runs past a cap mark. Never amber or red. [contentDescription] says
 * the numbers.
 */
@Composable
fun DsLoadMeter(
    segments: ImmutableList<DsLoadSegment>,
    budget: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    isWide: Boolean = false,
) {
    val colors = DsTheme.colors
    val frame = DsTheme.frame
    val gap = DsTheme.space.space2
    val shortest = DsTheme.space.space4
    val thickness = if (isWide) {
        frame.meterWide
    } else {
        frame.meter
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(thickness)
            .clearAndSetSemantics {
                role = Role.Image
                this.contentDescription = contentDescription
            }
            .drawBehind {
                val used = segments.sumOf { segment -> segment.points }
                val total = maxOf(used, budget)
                val free = (budget - used).coerceAtLeast(0)
                val parts = segments.map { segment ->
                    segment.points to when (segment.weight) {
                        DsLoadWeight.Light -> colors.loadLight
                        DsLoadWeight.Normal -> colors.loadNormal
                        DsLoadWeight.Heavy -> colors.loadHeavy
                    }
                } + (free to colors.border01)
                val drawn = parts.filter { (points, _) -> points > 0 }
                if (drawn.isEmpty()) {
                    return@drawBehind
                }
                val room = size.width - gap.toPx() * (drawn.size - 1)
                val radius = CornerRadius(x = size.height / 2, y = size.height / 2)
                val isRtl = layoutDirection == LayoutDirection.Rtl
                var from = 0f
                drawn.forEach { (points, color) ->
                    val length = (room * points / total).coerceAtLeast(shortest.toPx())
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(
                            x = if (isRtl) {
                                size.width - from - length
                            } else {
                                from
                            },
                            y = 0f,
                        ),
                        size = Size(width = length, height = size.height),
                        cornerRadius = radius,
                    )
                    from += length + gap.toPx()
                }
                if (used > budget) {
                    val width = frame.meterCap.toPx()
                    val fromStart = size.width * budget / total
                    val x = if (isRtl) {
                        size.width - fromStart - width
                    } else {
                        fromStart
                    }
                    drawRect(
                        color = colors.content01,
                        topLeft = Offset(x = x, y = -shortest.toPx()),
                        size = Size(width = width, height = size.height + shortest.toPx() * 2),
                    )
                }
            },
    )
}

@DsAccentsPreview
@Composable
private fun Preview(@PreviewParameter(DsLoadMeterPreviewProvider::class) preview: DsLoadMeterPreview) {
    DsLoadMeter(
        segments = preview.segments,
        budget = preview.budget,
        contentDescription = "Load",
        modifier = Modifier.padding(horizontal = DsTheme.space.gutter, vertical = DsTheme.space.space4),
        isWide = preview.isWide,
    )
}
