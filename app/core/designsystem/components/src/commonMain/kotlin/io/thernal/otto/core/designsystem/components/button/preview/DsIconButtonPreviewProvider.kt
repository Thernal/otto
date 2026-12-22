package io.thernal.otto.core.designsystem.components.button.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.core.designsystem.components.density.DsDensity

internal class DsIconButtonPreviewProvider : PreviewParameterProvider<DsDensity> {
    override val values: Sequence<DsDensity> = sequenceOf(DsDensity.Touch, DsDensity.Desk)
}
