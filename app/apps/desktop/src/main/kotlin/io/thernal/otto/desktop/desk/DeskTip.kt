package io.thernal.otto.desktop.desk

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.tooltip.DsTooltip

/** A tooltip over [content], shown on hover: "what it does", then its shortcut after two spaces. */
@Composable
internal fun DeskTip(
    text: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    DsTooltip(text = text, modifier = modifier, content = content)
}
