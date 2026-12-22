package io.thernal.otto.core.designsystem.components.icon

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.text.LocalContentColor
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * A stroked icon (Lucide) in [tint], the container's colour by default, redrawn at [stroke]. [contentDescription]
 * is `null` only when the icon repeats what the text beside it says.
 */
@Composable
fun DsIcon(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = DsTheme.size.iconMd,
    tint: Color = Color.Unspecified,
    stroke: Float = DsTheme.stroke.icon,
) {
    val stroked = remember(icon, stroke) { icon.withStroke(stroke) }
    val color = tint
        .takeOrElse { LocalContentColor.current }
        .takeOrElse { DsTheme.colors.content01 }

    Image(
        painter = rememberVectorPainter(stroked),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        colorFilter = ColorFilter.tint(color),
    )
}

@DsPreview
@Composable
private fun Preview() {
    Row {
        DsIcon(icon = Lucide.Check, contentDescription = null)
        DsIcon(
            icon = Lucide.Check,
            contentDescription = null,
            size = DsTheme.size.iconXl,
            stroke = DsTheme.stroke.iconHeavy,
        )
    }
}
