package io.thernal.otto.core.designsystem.components.menu

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.House
import com.composables.icons.lucide.LayoutList
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * One choice of a menu: [icon], then [text] on one line, pressed over the whole row and a touch target tall. In a
 * menu that wraps its items, give the column `width(IntrinsicSize.Max)` and each item `fillMaxWidth()`. A [shortcut]
 * stands after the text in the quiet ink; a [caption] under the text says what the choice takes ("From the gallery").
 * With [isEnabled] off the row is quiet and is not pressed.
 */
@Composable
fun DsMenuItem(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shortcut: String? = null,
    isEnabled: Boolean = true,
    caption: String? = null,
) {
    val space = DsTheme.space
    val colors = DsTheme.colors
    val rowAlpha = if (isEnabled) {
        1f
    } else {
        DsTheme.metrics.opacityQuiet
    }
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .alpha(rowAlpha)
            .pressable(onPress = onClick, interactionSource = interactionSource, enabled = isEnabled)
            .defaultMinSize(minHeight = DsTheme.size.targetMin)
            .padding(horizontal = space.space16),
        horizontalArrangement = Arrangement.spacedBy(space.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsIcon(icon = icon, contentDescription = null, size = DsTheme.size.iconMd, tint = colors.content02)
        if (caption == null) {
            DsText(text = text, style = DsTheme.typography.body, color = colors.content01, maxLines = 1)
        } else {
            Column(modifier = Modifier.padding(vertical = space.space6)) {
                DsText(text = text, style = DsTheme.typography.body, color = colors.content01, maxLines = 1)
                DsText(text = caption, style = DsTheme.typography.caption, color = colors.content02, maxLines = 1)
            }
        }
        if (shortcut != null) {
            Spacer(modifier = Modifier.weight(1f))
            DsText(text = shortcut, style = DsTheme.typography.body, color = colors.content02, maxLines = 1)
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    Column(modifier = Modifier.width(IntrinsicSize.Max)) {
        DsMenuItem(text = "Sessions", icon = Lucide.LayoutList, onClick = {}, modifier = Modifier.fillMaxWidth())
        DsMenuItem(text = "Switch to personal", icon = Lucide.House, onClick = {}, modifier = Modifier.fillMaxWidth())
    }
}
