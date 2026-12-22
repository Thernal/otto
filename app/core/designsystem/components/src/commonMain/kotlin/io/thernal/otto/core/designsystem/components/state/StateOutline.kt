package io.thernal.otto.core.designsystem.components.state

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** A plain outline glyph, no disc: the states that are only a shape. */
@Composable
internal fun StateOutline(
    icon: ImageVector,
    tint: Color,
    size: Dp,
) {
    DsIcon(
        icon = icon,
        contentDescription = null,
        size = size * DsTheme.frame.glyphIconShare,
        tint = tint,
    )
}
