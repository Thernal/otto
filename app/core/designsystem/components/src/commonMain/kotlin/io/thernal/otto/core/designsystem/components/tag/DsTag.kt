package io.thernal.otto.core.designsystem.components.tag

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ShieldAlert
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.swatch.DsSwatch
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.text.rememberChWidth
import io.thernal.otto.core.designsystem.foundation.color.DsHue
import io.thernal.otto.core.designsystem.foundation.color.hue
import androidx.compose.ui.tooling.preview.PreviewParameter
import io.thernal.otto.core.designsystem.components.tag.preview.DsTagPreviewProvider
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

private val TagPadding = PaddingValues(horizontal = DsTheme.space.space8)

/**
 * A small tonal label: in the tertiary container, or — with a [hue] — in that hue's container with its swatch before
 * the text, naming the thing the hue stands for. With [onClick] it is pressed, and its hit area is a chip's height
 * rather than the touch floor: it sits in a line of text, which a 48 dp row would push apart. [onClickLabel] says
 * what the press does. A tag with a [hue] is a task's: it is [DsTheme.frame]'s `tagChars` wide at most, its swatch
 * kept and its name cut with an ellipsis, so a long name never moves what is beside it; [isCapped] says otherwise.
 */
@Composable
fun DsTag(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    hue: DsHue? = null,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    isCapped: Boolean = hue != null,
) {
    val scheme = MaterialTheme.colorScheme
    val typography = DsTheme.typography
    val shape = DsTheme.rounding.radiusXs
    val container = hue?.container ?: scheme.tertiaryContainer
    val ink = hue?.onContainer ?: scheme.onTertiaryContainer
    val interactionSource = remember { MutableInteractionSource() }
    val textStyle = typography.caption.copy(fontWeight = typography.weights.medium)
    val widthLimit = if (isCapped) {
        Modifier.widthIn(max = rememberChWidth(style = textStyle, count = DsTheme.frame.tagChars))
    } else {
        Modifier
    }

    Box(
        modifier = if (onClick != null) {
            modifier
                .defaultMinSize(minHeight = DsTheme.size.chip)
                .clip(shape)
                .pressable(onPress = onClick, interactionSource = interactionSource, label = onClickLabel)
        } else {
            modifier
        },
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = widthLimit
                .height(DsTheme.frame.tag)
                .background(color = container, shape = shape)
                .padding(TagPadding),
            horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space6),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hue != null) {
                DsSwatch(color = hue.accent)
            }
            if (icon != null) {
                DsIcon(icon = icon, contentDescription = null, size = DsTheme.size.iconSm, tint = ink)
            }
            DsText(
                text = text,
                style = textStyle,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview(@PreviewParameter(DsTagPreviewProvider::class) name: String) {
    Column(verticalArrangement = Arrangement.spacedBy(DsTheme.space.space8)) {
        DsTag(text = "Approval", icon = Lucide.ShieldAlert)
        DsTheme.colors.hues.indices.forEach { place ->
            DsTag(text = name, hue = DsTheme.colors.hue(place), onClick = {})
        }
    }
}
