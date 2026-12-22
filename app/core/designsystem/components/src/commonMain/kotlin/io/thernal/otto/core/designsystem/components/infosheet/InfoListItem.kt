package io.thernal.otto.core.designsystem.components.infosheet

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.path.RepoPath
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

@Composable
internal fun InfoListItem(
    row: DsInfoRow,
    modifier: Modifier = Modifier,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val interactionSource = remember { MutableInteractionSource() }
    val onClick = row.onClick

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .pressable(onPress = onClick, interactionSource = interactionSource)
                        .defaultMinSize(minHeight = DsTheme.size.targetMin)
                } else {
                    Modifier.semantics(mergeDescendants = true) {}
                },
            )
            .padding(vertical = space.space10),
        horizontalArrangement = Arrangement.spacedBy(space.space12),
    ) {
        DsIcon(
            icon = row.icon,
            contentDescription = null,
            modifier = Modifier.padding(top = space.space2),
            size = DsTheme.size.iconSm,
            tint = colors.content02,
        )
        DsText(
            text = row.label,
            modifier = Modifier.weight(LABEL_SHARE),
            style = typography.label,
            color = colors.content02,
        )
        Column(modifier = Modifier.weight(1f - LABEL_SHARE)) {
            DsText(
                text = row.value,
                style = typography.label,
                color = if (onClick != null) {
                    colors.interactive02
                } else {
                    colors.content01
                },
            )
            val detail = row.detail
            if (detail != null && row.isDetailCode) {
                RepoPath(path = detail, style = typography.caption, color = colors.content02)
            } else if (detail != null) {
                DsText(
                    text = detail,
                    style = typography.caption,
                    color = colors.content02,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private const val LABEL_SHARE = 0.34f
