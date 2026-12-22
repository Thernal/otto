package io.thernal.otto.core.designsystem.components.page

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** A screen's surface, edge to edge. Insets are the content's. */
@Composable
fun DsPage(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DsTheme.colors.background01),
        content = content,
    )
}

@DsPreview
@Composable
private fun Preview() {
    DsPage {
        DsText(text = "Otto")
    }
}
