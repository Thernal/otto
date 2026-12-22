package io.thernal.otto.core.designsystem.components.worker.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider

internal class DsContextRingPreviewProvider : PreviewParameterProvider<Float> {
    override val values: Sequence<Float> = sequenceOf(0f, 0.18f, 0.42f, 0.61f, 1f)
}
