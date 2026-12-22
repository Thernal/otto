package io.thernal.otto.desktop.desk

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** A shortcut as a small outlined chip: `⌘K`. */
@Composable
internal fun DeskKeyChip(
    text: String,
    modifier: Modifier = Modifier,
) {
    DsText(
        text = text,
        modifier = modifier
            .clip(DsTheme.rounding.radiusXs)
            .border(DsTheme.borderWidth.hairline, DsTheme.colors.border02, DsTheme.rounding.radiusXs)
            .padding(horizontal = DsTheme.space.space6, vertical = DsTheme.space.space2),
        style = DsTheme.typography.caption,
        color = DsTheme.colors.content02,
        maxLines = 1,
    )
}
