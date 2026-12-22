package io.thernal.otto.core.designsystem.components.sidenav

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.tooltip.DsTooltip

/** [content] with a hover tooltip of [text]; without [text] it is [content] alone. */
@Composable
internal fun DsSideNavTip(
    text: String?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (text == null) {
        Box(modifier = modifier) { content() }
        return
    }
    DsTooltip(text = text, modifier = modifier, content = content)
}
