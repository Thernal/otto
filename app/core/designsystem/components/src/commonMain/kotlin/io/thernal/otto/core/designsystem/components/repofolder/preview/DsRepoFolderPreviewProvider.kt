package io.thernal.otto.core.designsystem.components.repofolder.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.state.DsState

internal class DsRepoFolderPreviewProvider : PreviewParameterProvider<DsRepoFolderPreview> {
    override val values: Sequence<DsRepoFolderPreview> = sequenceOf(
        DsRepoFolderPreview(
            name = "Otto · app",
            path = "~/Desktop/Projects/Otto/app/ComposeMultiplatform",
            count = 3,
            state = DsState.Working,
        ),
        DsRepoFolderPreview(
            name = "Atlas",
            path = "~/Desktop/Projects/Atlas",
            count = 12,
            isOpen = false,
            state = DsState.Needs,
            tag = "Question",
        ),
        DsRepoFolderPreview(
            name = "Otto · mac",
            path = "~/Desktop/Projects/Otto/mac",
            count = 1,
            density = DsDensity.Desk,
            state = DsState.Idle,
        ),
    )
}
