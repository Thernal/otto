package io.thernal.otto.core.designsystem.components.subagents.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.subagents.DsSubagentsStatus

internal class DsSubagentsKeyPreviewProvider : PreviewParameterProvider<DsSubagentsKeyPreview> {
    override val values: Sequence<DsSubagentsKeyPreview> = sequenceOf(
        DsSubagentsKeyPreview(count = 3, waiting = 0, status = DsSubagentsStatus.Running),
        DsSubagentsKeyPreview(count = 3, waiting = 2, status = DsSubagentsStatus.Waiting),
        DsSubagentsKeyPreview(count = 3, waiting = 0, status = DsSubagentsStatus.Done),
        DsSubagentsKeyPreview(count = 3, waiting = 1, status = DsSubagentsStatus.Waiting, density = DsDensity.Desk),
    )
}
