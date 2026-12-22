package io.thernal.otto.core.designsystem.components.choices.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.core.designsystem.components.choices.DsChoice
import io.thernal.otto.core.designsystem.components.density.DsDensity
import kotlinx.collections.immutable.persistentListOf

internal class DsChoicesPreviewProvider : PreviewParameterProvider<DsChoicesPreview> {
    override val values: Sequence<DsChoicesPreview> = sequenceOf(
        DsChoicesPreview(
            question = "Where should a question tap land?",
            choices = persistentListOf(
                DsChoice(text = "At the question card", detail = "Scrolled to it, marked", isPick = true),
                DsChoice(text = "At the end of the chat"),
            ),
        ),
        DsChoicesPreview(
            question = "New MCP server: artoo",
            choices = persistentListOf(
                DsChoice(text = "Use all its servers"),
                DsChoice(text = "Use this server", isPick = true),
                DsChoice(text = "Continue without it"),
            ),
            selected = 1,
            escapeLabel = "Esc",
        ),
        DsChoicesPreview(
            question = "Run cargo test?",
            choices = persistentListOf(
                DsChoice(text = "Yes", isPick = true),
                DsChoice(text = "Always allow cargo test"),
                DsChoice(text = "No"),
            ),
            hint = "↑ ↓ ↩ pick · Esc hide",
            density = DsDensity.Desk,
        ),
    )
}
