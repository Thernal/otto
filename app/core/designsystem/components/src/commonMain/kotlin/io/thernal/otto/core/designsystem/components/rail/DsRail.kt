package io.thernal.otto.core.designsystem.components.rail

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * A row that scrolls sideways, each item as wide as it is. It bleeds to the screen's edges: put it full width,
 * outside the gutter — it pads its items by the gutter itself, so they scroll under the edge.
 */
@Composable
fun DsRail(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = DsTheme.space.gutter),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space6),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@DsPreview
@Composable
private fun Preview() {
    DsRail {
        DsText(text = "All")
        DsText(text = "personal")
        DsText(text = "client")
    }
}
