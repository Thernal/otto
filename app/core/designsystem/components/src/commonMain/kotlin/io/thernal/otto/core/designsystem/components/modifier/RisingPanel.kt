package io.thernal.otto.core.designsystem.components.modifier

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** A panel that rises from the input over the chat: the page's colour, rounded at the top, a hairline and an upward shadow. */
@Composable
internal fun Modifier.risingPanel(): Modifier {
    val shape = DsTheme.rounding.radiusSheet
    val elevation = DsTheme.elevation

    return dropShadow(
        shape = shape,
        shadow = Shadow(
            radius = elevation.riseRadius,
            color = elevation.riseColor,
            offset = DpOffset(x = 0.dp, y = elevation.riseOffset),
        ),
    )
        .background(color = DsTheme.colors.background01, shape = shape)
        .border(width = DsTheme.borderWidth.hairline, color = DsTheme.colors.border01, shape = shape)
}
