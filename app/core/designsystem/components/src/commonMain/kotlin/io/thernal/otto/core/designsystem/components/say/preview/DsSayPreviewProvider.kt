package io.thernal.otto.core.designsystem.components.say.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.say.DsSayLanded
import io.thernal.otto.core.designsystem.components.state.DsState
import kotlinx.collections.immutable.persistentListOf

internal class DsSayPreviewProvider : PreviewParameterProvider<DsSayPreview> {
    override val values: Sequence<DsSayPreview> = sequenceOf(
        DsSayPreview(
            title = "Opened an agent in Otto · app",
            description = "Opus, in its own worktree on agent/3.",
            linkLabel = "Open",
        ),
        DsSayPreview(
            title = "Tell me what to do, and where",
            description = "“Open an agent in Otto mac” is enough: I find the repo in your project hubs.",
            isOpen = true,
            keys = persistentListOf("Otto · app", "Otto · mac", "Atlas"),
        ),
        DsSayPreview(
            title = "Notification taps asks where a question tap should land",
            description = "At the question card, or at the end of the chat.",
            isOpen = true,
            state = DsState.Needs,
            landed = DsSayLanded.Attention,
        ),
        DsSayPreview(
            title = "Release check failed",
            description = "Two tests failed in the release build.",
            state = DsState.Failed,
            landed = DsSayLanded.Failed,
            linkLabel = "Open",
            density = DsDensity.Desk,
        ),
    )
}
