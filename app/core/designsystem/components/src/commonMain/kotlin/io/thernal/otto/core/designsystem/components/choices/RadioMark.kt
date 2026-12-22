package io.thernal.otto.core.designsystem.components.choices

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** A radio's ring, with a dot while it is chosen. It describes nothing: its row does. */
@Composable
internal fun RadioMark(
    isSelected: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val stroke = DsTheme.size.radioStroke

    Box(
        modifier = modifier
            .size(DsTheme.frame.glyphSmall)
            .drawBehind {
                val width = stroke.toPx()
                drawCircle(color = color, radius = (size.minDimension - width) / 2, style = Stroke(width = width))
                if (isSelected) {
                    drawCircle(color = color, radius = size.minDimension / DOT_DIVISOR)
                }
            },
    )
}

private const val DOT_DIVISOR = 4
