package io.thernal.otto.features.sessions.api.presentation.pane

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/**
 * Draws the archive — the closed chats, searched — as a tab of another feature's layout, with its own state: what it
 * opens goes on the navigator the pane is given as `LocalNavigator`.
 */
interface ArchivePaneRenderer {
    @Composable
    fun Render(modifier: Modifier)
}

val LocalArchivePaneRenderer = compositionLocalOf<ArchivePaneRenderer> { PreviewArchivePaneRenderer }

/** Draws nothing, so a preview of the layout around the pane composes without the feature installed. */
private object PreviewArchivePaneRenderer : ArchivePaneRenderer {
    @Composable
    override fun Render(modifier: Modifier) {
        // Intentionally empty: a preview renders the layout, not the pane inside it.
    }
}

@Composable
fun ArchivePane(modifier: Modifier = Modifier) {
    LocalArchivePaneRenderer.current.Render(modifier = modifier)
}
