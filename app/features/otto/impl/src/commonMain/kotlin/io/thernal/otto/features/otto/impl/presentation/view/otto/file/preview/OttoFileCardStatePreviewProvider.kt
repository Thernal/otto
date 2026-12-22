package io.thernal.otto.features.otto.impl.presentation.view.otto.file.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoFileCardState
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileKind
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFilePhase

internal class OttoFileCardStatePreviewProvider : PreviewParameterProvider<OttoFileCardState> {
    private val report = OttoFileItem(
        fileId = "f1",
        name = "shopfront-regress-report.md",
        mime = "text/markdown",
        size = "12.4 KB",
        kind = OttoFileKind.Markdown,
        title = "The regress run on the 1.4 build: what passed, what did not",
        path = "~/.cache/otto-work/outgoing/2026-11-21/shopfront-regress-report.md",
    )

    override val values = sequenceOf(
        OttoFileCardState(file = report, phase = OttoFilePhase.OnMac),
        OttoFileCardState(file = report, phase = OttoFilePhase.Downloading(progress = 0.4f)),
        OttoFileCardState(file = report, phase = OttoFilePhase.Saved),
        OttoFileCardState(file = report, phase = OttoFilePhase.Gone),
        OttoFileCardState(file = report, phase = OttoFilePhase.Failed),
        OttoFileCardState(
            file = report.copy(name = "screenshot.png", mime = "image/png", kind = OttoFileKind.Image, title = null),
            phase = OttoFilePhase.OnMac,
        ),
    )
}
