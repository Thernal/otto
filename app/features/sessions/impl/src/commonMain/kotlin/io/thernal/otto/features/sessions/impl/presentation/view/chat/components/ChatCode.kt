package io.thernal.otto.features.sessions.impl.presentation.view.chat.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * A command's or a screen's lines in the code font, as wide as they are: they scroll both ways inside a limit, and a
 * screen that is [isFollowed] keeps its last line in sight.
 */
@Composable
internal fun ChatCode(
    text: String,
    isFollowed: Boolean,
    modifier: Modifier = Modifier,
) {
    val vertical = rememberScrollState()

    LaunchedEffect(key1 = text, key2 = isFollowed) {
        if (isFollowed) {
            vertical.scrollTo(Int.MAX_VALUE)
        }
    }
    SelectionContainer(
        modifier = modifier
            .fillMaxWidth()
            .background(color = DsTheme.colors.background03, shape = DsTheme.rounding.radiusSm)
            .heightIn(max = MaxHeight)
            .verticalScroll(vertical)
            .horizontalScroll(rememberScrollState())
            .padding(DsTheme.space.space12),
    ) {
        DsText(
            text = text,
            style = DsTheme.typography.caption.copy(fontFamily = DsTheme.typography.fonts.mono),
            color = DsTheme.colors.content01,
        )
    }
}

/** The point's title stays in sight above a long screen. */
private val MaxHeight = 240.dp

@DsPreview
@Composable
private fun Preview() {
    ChatCode(
        text = "New MCP server found in .mcp.json\n❯ 1. Use this server\n  2. Continue without it",
        isFollowed = false,
    )
}
