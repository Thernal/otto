package io.thernal.otto.features.otto.impl.presentation.view.viewer.mapper

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import io.thernal.otto.core.presentation.api.compose.state.select
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileKind
import io.thernal.otto.features.otto.impl.presentation.view.viewer.components.OttoViewerBodyState
import io.thernal.otto.features.otto.impl.presentation.view.viewer.contract.OttoViewerState

@Composable
internal fun State<OttoViewerState>.toOttoViewerBodyState(kind: OttoFileKind): State<OttoViewerBodyState> {
    return select { screen ->
        OttoViewerBodyState(
            text = screen.text,
            isMarkdown = kind == OttoFileKind.Markdown,
            isMissing = screen.isLoaded && screen.path == null,
            isCut = screen.isCut,
        )
    }
}

@Composable
internal fun State<OttoViewerState>.toOttoViewerHasShare(): State<Boolean> {
    return select { screen -> screen.path != null }
}
