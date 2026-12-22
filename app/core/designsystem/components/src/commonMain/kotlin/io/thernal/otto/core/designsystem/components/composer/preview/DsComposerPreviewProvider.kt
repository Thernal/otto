package io.thernal.otto.core.designsystem.components.composer.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.core.designsystem.components.density.DsDensity

internal class DsComposerPreviewProvider : PreviewParameterProvider<DsComposerPreview> {
    override val values: Sequence<DsComposerPreview> = sequenceOf(
        DsComposerPreview(text = ""),
        DsComposerPreview(text = "Which screens are still on v1, and when does the admin panel switch over to v2?"),
        DsComposerPreview(text = "", density = DsDensity.Desk),
        DsComposerPreview(text = "Approve it", density = DsDensity.Desk),
    )
}
