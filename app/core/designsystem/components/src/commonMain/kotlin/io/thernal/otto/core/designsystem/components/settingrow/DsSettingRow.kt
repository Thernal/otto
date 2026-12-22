package io.thernal.otto.core.designsystem.components.settingrow

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mic
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * A setting: an icon, a word or two for it, and its [value] or its own control in [trailing]. With [onClick] the whole
 * row is pressed.
 */
@Composable
fun DsSettingRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = DsTheme.colors
    val space = DsTheme.space
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier.pressable(onPress = onClick, interactionSource = interactionSource)
                } else {
                    Modifier
                },
            )
            .defaultMinSize(minHeight = DsTheme.size.targetMin)
            .padding(vertical = space.space8),
        horizontalArrangement = Arrangement.spacedBy(space.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsIcon(icon = icon, contentDescription = null, tint = colors.content02)
        DsText(text = title, modifier = Modifier.weight(1f), style = DsTheme.typography.bodyLg)
        if (value != null) {
            DsText(
                text = value,
                style = DsTheme.typography.body,
                color = colors.content02,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
    }
}

@DsPreview
@Composable
private fun Preview() {
    DsSettingRow(icon = Lucide.Mic, title = "Input", value = "Dictation", onClick = {})
}
