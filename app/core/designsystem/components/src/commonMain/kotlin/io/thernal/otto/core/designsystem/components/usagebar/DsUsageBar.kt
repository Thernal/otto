package io.thernal.otto.core.designsystem.components.usagebar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.LayoutDirection
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.color.loadHeavy
import io.thernal.otto.core.designsystem.foundation.color.loadNormal
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * How much of a limit is used: the [label] and the [percent] over a bar with a tick at [mark], and [detail] under it.
 * From the mark on the bar changes its hue — never amber or red. A screen reader says all of it as one.
 */
@Composable
fun DsUsageBar(
    label: String,
    percent: Int,
    mark: Int,
    modifier: Modifier = Modifier,
    detail: String? = null,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val frame = DsTheme.frame
    val overhang = DsTheme.space.space2
    val tick = DsTheme.borderWidth.strong
    val isPast = percent >= mark
    val spoken = listOfNotNull(label, "$percent%", detail).joinToString()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = spoken },
        verticalArrangement = Arrangement.spacedBy(DsTheme.space.space4),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            DsText(text = label, modifier = Modifier.weight(1f), style = typography.label)
            DsText(
                text = "$percent%",
                style = typography.label.copy(fontWeight = typography.weights.medium),
                maxLines = 1,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(frame.meterWide)
                .drawBehind {
                    val isRtl = layoutDirection == LayoutDirection.Rtl
                    val radius = CornerRadius(x = size.height / 2, y = size.height / 2)
                    val length = size.width * percent.coerceIn(0, FULL) / FULL
                    drawRoundRect(color = colors.border01, cornerRadius = radius)
                    drawRoundRect(
                        color = if (isPast) {
                            colors.loadHeavy
                        } else {
                            colors.loadNormal
                        },
                        topLeft = Offset(
                            x = if (isRtl) {
                                size.width - length
                            } else {
                                0f
                            },
                            y = 0f,
                        ),
                        size = Size(width = length, height = size.height),
                        cornerRadius = radius,
                    )
                    val width = tick.toPx()
                    val fromStart = size.width * mark.coerceIn(0, FULL) / FULL
                    drawRect(
                        color = colors.content01,
                        topLeft = Offset(
                            x = if (isRtl) {
                                size.width - fromStart - width
                            } else {
                                fromStart
                            },
                            y = -overhang.toPx(),
                        ),
                        size = Size(width = width, height = size.height + overhang.toPx() * 2),
                    )
                },
        ) {}
        if (detail != null) {
            DsText(text = detail, style = typography.caption, color = colors.content02)
        }
    }
}

private const val FULL = 100

@DsPreview
@Composable
private fun Preview() {
    Column(verticalArrangement = Arrangement.spacedBy(DsTheme.space.space12)) {
        DsUsageBar(label = "5 hours", percent = 64, mark = 70, detail = "resets 17:00")
        DsUsageBar(label = "5 hours", percent = 74, mark = 70, detail = "resets 17:00 · past 70%")
    }
}
