package io.thernal.otto.core.designsystem.components.subagents.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.state.DsState

internal class DsSubagentRowPreviewProvider : PreviewParameterProvider<DsSubagentRowPreview> {
    override val values: Sequence<DsSubagentRowPreview> = sequenceOf(
        DsSubagentRowPreview(
            name = "Tablet layout",
            line = "Should the rail stay on a tablet in portrait?",
            state = DsState.Needs,
            tag = "Question",
        ),
        DsSubagentRowPreview(name = "Deep link routes", line = "Editing OttoDeepLinks.kt", state = DsState.Working),
        DsSubagentRowPreview(name = "Release notes", line = "Done", state = DsState.Done),
        DsSubagentRowPreview(
            name = "Tablet layout of the release candidate for the internal track",
            line = "Stuck on a failing build",
            state = DsState.Failed,
            tag = "Failed",
            density = DsDensity.Desk,
        ),
    )
}
