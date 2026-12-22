package io.thernal.otto.features.otto.impl.presentation.view.viewer.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.features.otto.impl.presentation.view.viewer.components.OttoViewerBodyState

internal class OttoViewerBodyStatePreviewProvider : PreviewParameterProvider<OttoViewerBodyState> {
    override val values = sequenceOf(
        OttoViewerBodyState(
            text = "# Regress report\n\nAll **12** criteria pass.\n\n- login\n- pairing",
            isMarkdown = true,
            isMissing = false,
            isCut = false,
        ),
        OttoViewerBodyState(
            text = "2026-11-21 09:12 build ok\n2026-11-21 09:14 tests ok\n\nDone.",
            isMarkdown = false,
            isMissing = false,
            isCut = true,
        ),
        OttoViewerBodyState(text = "", isMarkdown = false, isMissing = true, isCut = false),
    )
}
