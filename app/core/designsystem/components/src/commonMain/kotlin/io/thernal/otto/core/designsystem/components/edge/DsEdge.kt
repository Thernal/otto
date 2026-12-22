package io.thernal.otto.core.designsystem.components.edge

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.LayoutDirection
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.color.hue
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * [content] with a thin, square-ended mark of [color] down its start side and a 12 dp inset from it, so a run of
 * blocks that belong together reads as one lane at a glance. Never the only sign: what the colour stands for is
 * written in the content. With no [color] it draws [content] alone, unpadded.
 */
@Composable
fun DsEdge(
    color: Color?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (color == null) {
        Box(modifier = modifier) { content() }
        return
    }
    val width = DsTheme.borderWidth.edge

    Box(
        modifier = modifier
            .drawBehind {
                val stroke = width.toPx()
                val x = if (layoutDirection == LayoutDirection.Rtl) {
                    size.width - stroke
                } else {
                    0f
                }
                drawRect(
                    color = color,
                    topLeft = Offset(x = x, y = 0f),
                    size = Size(width = stroke, height = size.height),
                )
            }
            .padding(start = width + DsTheme.space.space12),
    ) {
        content()
    }
}

@DsPreview
@Composable
private fun Preview() {
    Column(verticalArrangement = Arrangement.spacedBy(DsTheme.space.space12)) {
        DsEdge(color = DsTheme.colors.hue(place = 0).accent) {
            DsText(text = "The regress test is done: 5 of 6 criteria pass.")
        }
        DsEdge(color = null) {
            DsText(text = "Good morning — three tasks run.")
        }
    }
}
