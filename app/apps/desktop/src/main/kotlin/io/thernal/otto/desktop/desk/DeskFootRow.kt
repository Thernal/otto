package io.thernal.otto.desktop.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** A place at the column's foot: its icon, its name, a count when there is one, and its key. */
@Composable
internal fun DeskFootRow(
    icon: ImageVector,
    label: String,
    count: Int?,
    chord: DeskChord,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val rule = DsTheme.borderWidth.hairline
    val fill = if (isSelected) colors.background03 else colors.background05
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(DsTheme.frame.rowRepoDesk)
            .background(fill)
            .drawBehind { drawLine(colors.border01, Offset.Zero, Offset(size.width, 0f), rule.toPx()) }
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { selected = isSelected }
            .clickable(onClickLabel = "Open $label", onClick = onClick)
            .padding(start = space.space16, end = space.space12),
        horizontalArrangement = Arrangement.spacedBy(space.space10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsIcon(icon = icon, contentDescription = null, size = DsTheme.size.iconSm, tint = colors.content02)
        DsText(text = label, style = typography.label, maxLines = 1)
        DsText(
            text = count?.toString().orEmpty(),
            modifier = Modifier.weight(1f),
            style = typography.labelNum,
            color = colors.content02,
            maxLines = 1,
        )
        DeskKeyChip(text = chord.label())
    }
}
