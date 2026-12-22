package io.thernal.otto.core.designsystem.components.topbar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Briefcase
import com.composables.icons.lucide.ChevronsUpDown
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.text.rememberChWidth
import io.thernal.otto.core.designsystem.foundation.color.DsHue
import io.thernal.otto.core.designsystem.foundation.color.profileWork
import io.thernal.otto.core.designsystem.foundation.dimension.withFontScale
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The mode the app shows, as a small outlined chip: [icon] and [label]. Its width is fixed, eight characters of the
 * label and the icon, so Work and Personal take the same room and nothing beside it moves. [description] is what a
 * screen reader says ("Work profile — open the Personal chat"). With [trailing], a small glyph after the label (the
 * up-and-down chevrons of a chip that switches), the width takes it in. With a [hue] it is tinted by it: its
 * container behind, its ink on the icon and the label, its accent as the edge.
 */
@Composable
fun DsModeChip(
    icon: ImageVector,
    label: String,
    description: String,
    modifier: Modifier = Modifier,
    trailing: ImageVector? = null,
    hue: DsHue? = null,
) {
    val typography = DsTheme.typography
    val space = DsTheme.space
    val trailingWidth = if (trailing != null) {
        DsTheme.size.iconSm + space.space4
    } else {
        0.dp
    }
    val width = rememberChWidth(style = typography.caption, count = LABEL_CHARS) +
        DsTheme.size.iconSm + space.space16 + trailingWidth

    val ink = hue?.onContainer ?: DsTheme.colors.content02
    val edge = hue?.accent ?: DsTheme.colors.border01
    val shape = DsTheme.rounding.radiusXs
    val fill = if (hue != null) {
        Modifier.background(color = hue.container, shape = shape)
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .clearAndSetSemantics { contentDescription = description }
            .width(width)
            .height(DsTheme.frame.tag.withFontScale())
            .then(fill)
            .border(width = DsTheme.borderWidth.hairline, color = edge, shape = shape),
        horizontalArrangement = Arrangement.spacedBy(space = space.space4, alignment = Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsIcon(icon = icon, contentDescription = null, size = DsTheme.size.iconSm, tint = ink)
        DsText(
            text = label,
            style = typography.caption,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailing != null) {
            DsIcon(
                icon = trailing,
                contentDescription = null,
                size = DsTheme.size.iconSm,
                tint = DsTheme.colors.content03,
            )
        }
    }
}

private const val LABEL_CHARS = 8

@DsPreview
@Composable
private fun Preview() {
    Column(verticalArrangement = Arrangement.spacedBy(DsTheme.space.space8)) {
        DsModeChip(
            icon = Lucide.Briefcase,
            label = "Personal",
            description = "Personal profile — its own chat with Otto",
            trailing = Lucide.ChevronsUpDown,
        )
        DsModeChip(
            icon = Lucide.Briefcase,
            label = "Work",
            description = "Work profile — open the Personal chat",
            hue = DsTheme.colors.profileWork,
        )
    }
}
