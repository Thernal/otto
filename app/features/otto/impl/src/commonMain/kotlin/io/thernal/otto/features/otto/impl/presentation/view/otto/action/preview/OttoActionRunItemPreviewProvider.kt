package io.thernal.otto.features.otto.impl.presentation.view.otto.action.preview

import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionRunItem
import androidx.compose.ui.tooling.preview.PreviewParameterProvider

internal class OttoActionRunItemPreviewProvider : PreviewParameterProvider<OttoActionRunItem> {
    override val values: Sequence<OttoActionRunItem> = sequenceOf(
        OttoActionPreviewData.tagRun,
        OttoActionPreviewData.scriptRun,
    )
}
