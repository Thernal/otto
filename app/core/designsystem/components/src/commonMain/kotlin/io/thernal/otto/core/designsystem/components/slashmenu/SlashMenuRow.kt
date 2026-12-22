package io.thernal.otto.core.designsystem.components.slashmenu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.dimension.withFontScale
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

@Composable
internal fun SlashMenuRow(
    item: DsSlashItem,
    isSelected: Boolean,
    onClick: () -> Unit,
    density: DsDensity,
    modifier: Modifier = Modifier,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val scheme = MaterialTheme.colorScheme
    val ink = if (isSelected) {
        scheme.onSecondaryContainer
    } else {
        colors.content01
    }
    val quietInk = if (isSelected) {
        scheme.onSecondaryContainer
    } else {
        colors.content02
    }
    val fill = if (isSelected) {
        scheme.secondaryContainer
    } else {
        Color.Transparent
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(DsTheme.rounding.radiusSm)
            .background(fill)
            .pointerHoverIcon(PointerIcon.Hand)
            .selectable(selected = isSelected, role = Role.DropdownList, onClick = onClick)
            .defaultMinSize(
                minHeight = when (density) {
                    DsDensity.Touch -> DsTheme.size.targetMin
                    DsDensity.Desk -> DsTheme.frame.keyDesk
                },
            )
            .padding(horizontal = space.space12),
        horizontalArrangement = Arrangement.spacedBy(space.space10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsIcon(icon = item.icon, contentDescription = null, size = DsTheme.size.iconSm, tint = quietInk)
        DsText(
            text = item.command,
            modifier = Modifier.widthIn(min = DsTheme.frame.slashCommand.withFontScale()),
            style = typography.label.copy(fontFamily = typography.fonts.mono, fontWeight = typography.weights.medium),
            color = ink,
            maxLines = 1,
        )
        DsText(
            text = item.value,
            modifier = Modifier.weight(1f),
            style = typography.label,
            color = quietInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
