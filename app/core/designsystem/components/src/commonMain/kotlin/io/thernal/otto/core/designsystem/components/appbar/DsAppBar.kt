package io.thernal.otto.core.designsystem.components.appbar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The top of a screen: [navigation] (a quiet key), then [content] across the rest. It owns the status bar
 * inset, so nothing below pads for it. It keeps the screen's side margin: a small key's glyph lines up with the
 * content below it, and without [navigation] the content starts on the margin itself.
 */
@Composable
fun DsAppBar(
    modifier: Modifier = Modifier,
    navigation: (@Composable () -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val space = DsTheme.space
    val key = DsButtonSize.small
    val keyEdge = space.gutter - (key.side - key.icon) / 2

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(DsTheme.colors.background01)
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets(top = space.space8)))
            .padding(
                start = if (navigation == null) {
                    space.gutter
                } else {
                    keyEdge
                },
                end = keyEdge,
                bottom = space.space8,
            )
            .defaultMinSize(minHeight = DsTheme.size.targetMin),
        horizontalArrangement = Arrangement.spacedBy(space.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        navigation?.invoke()
        content()
    }
}

@DsPreview
@Composable
private fun Preview() {
    DsAppBar(
        navigation = {
            DsIconButton(
                icon = Lucide.ArrowLeft,
                contentDescription = "Back",
                onClick = {},
                emphasis = DsButtonEmphasis.quiet,
                size = DsButtonSize.small,
            )
        },
    ) {
        DsText(text = "Pair", style = DsTheme.typography.title)
    }
}
