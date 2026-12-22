package io.thernal.otto.desktop.desk

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.File
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * A file as a chip: its [picture] small, or a file glyph, its [name] and [size]. [onOpen] opens it; [onRemove] adds
 * the × that takes it off a message not sent yet.
 */
@Composable
internal fun DeskFileChip(
    name: String,
    size: String?,
    picture: ImageBitmap?,
    modifier: Modifier = Modifier,
    onOpen: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
) {
    val colors = DsTheme.colors
    Row(
        modifier = modifier
            .widthIn(max = MAX_WIDTH)
            .clip(DsTheme.rounding.radiusMd)
            .background(colors.background02)
            .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
            .padding(start = DsTheme.space.space8, end = DsTheme.space.space4, top = DsTheme.space.space6, bottom = DsTheme.space.space6),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (picture != null) {
            Image(
                bitmap = picture,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(THUMB).clip(DsTheme.rounding.radiusSm),
            )
        } else {
            DsIcon(icon = Lucide.File, contentDescription = null, size = DsTheme.size.iconMd, tint = colors.content02)
        }
        Column(modifier = Modifier.weight(1f, fill = false)) {
            DsText(
                text = name,
                style = DsTheme.typography.label,
                color = colors.content01,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            size?.let { DsText(text = it, style = DsTheme.typography.caption, color = colors.content02, maxLines = 1) }
        }
        if (onRemove != null) {
            DsIconButton(
                icon = Lucide.X,
                contentDescription = "Remove $name",
                onClick = onRemove,
                emphasis = DsButtonEmphasis.quiet,
                size = DsButtonSize.small,
                density = DsDensity.Desk,
            )
        }
    }
}

private val MAX_WIDTH = 280.dp
private val THUMB = 32.dp
