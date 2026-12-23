package io.thernal.otto.features.sessions.api.presentation.pane

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/** Draws one session's terminal, typed at directly, with the keys a phone lacks, under another feature's head. */
interface TerminalPaneRenderer {
    @Composable
    fun Render(
        params: TerminalPaneParams,
        modifier: Modifier,
    )
}

val LocalTerminalPaneRenderer = compositionLocalOf<TerminalPaneRenderer> { PreviewTerminalPaneRenderer }

/** Draws nothing, so a preview of the layout around the pane composes without the feature installed. */
private object PreviewTerminalPaneRenderer : TerminalPaneRenderer {
    @Composable
    override fun Render(
        params: TerminalPaneParams,
        modifier: Modifier,
    ) {
        // Intentionally empty: a preview renders the layout, not the pane inside it.
    }
}

@Composable
fun TerminalPane(
    params: TerminalPaneParams,
    modifier: Modifier = Modifier,
) {
    LocalTerminalPaneRenderer.current.Render(params = params, modifier = modifier)
}
