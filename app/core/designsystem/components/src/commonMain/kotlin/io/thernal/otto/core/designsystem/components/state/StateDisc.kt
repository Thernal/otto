package io.thernal.otto.core.designsystem.components.state

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** A filled disc with a heavy glyph in it: the two states that have a colour. */
@Composable
internal fun StateDisc(
    container: Color,
    icon: ImageVector,
    ink: Color,
    size: Dp,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(color = container, shape = DsTheme.rounding.radiusPill),
        contentAlignment = Alignment.Center,
    ) {
        DsIcon(
            icon = icon,
            contentDescription = null,
            size = size * DsTheme.frame.glyphDiscShare,
            tint = ink,
            stroke = DsTheme.frame.glyphStrokeHeavy,
        )
    }
}
