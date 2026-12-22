package io.thernal.otto.features.otto.impl.presentation.view.viewer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.page.DsPage
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileKind
import io.thernal.otto.features.otto.impl.presentation.view.viewer.components.OttoViewerBar
import io.thernal.otto.features.otto.impl.presentation.view.viewer.components.OttoViewerBarCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.viewer.components.OttoViewerBody
import io.thernal.otto.features.otto.impl.presentation.view.viewer.contract.OttoViewerState
import io.thernal.otto.features.otto.impl.presentation.view.viewer.mapper.toOttoViewerBodyState
import io.thernal.otto.features.otto.impl.presentation.view.viewer.mapper.toOttoViewerHasShare

@Composable
internal fun OttoViewerContent(
    state: State<OttoViewerState>,
    name: String,
    kind: OttoFileKind,
    callbacks: OttoViewerBarCallbacks,
    modifier: Modifier = Modifier,
) {
    DsPage(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            OttoViewerBar(name = name, hasShare = state.toOttoViewerHasShare().value, callbacks = callbacks)
            OttoViewerBody(state = state.toOttoViewerBodyState(kind = kind), modifier = Modifier.weight(1f))
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    OttoViewerContent(
        state = rememberUpdatedState(
            OttoViewerState(isLoaded = true, path = "/otto-files/f/report.md", text = "# Report"),
        ),
        name = "report.md",
        kind = OttoFileKind.Markdown,
        callbacks = OttoViewerBarCallbacks(onBack = {}, onShare = {}),
    )
}
