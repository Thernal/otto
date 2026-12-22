package io.thernal.otto.features.sessions.impl.presentation.pane

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.features.sessions.api.presentation.pane.ArchivePaneRenderer
import io.thernal.otto.features.sessions.impl.presentation.view.archive.ArchiveView

class ArchivePaneRendererImpl : ArchivePaneRenderer {
    @Composable
    override fun Render(modifier: Modifier) {
        Box(modifier = modifier) {
            ArchiveView()
        }
    }
}
