package io.thernal.otto.features.sessions.impl.domain.model

/**
 * What may follow `/` in a session's chat: [name] without the `/`, [args] what follows it as its own file hints
 * (`<model>`), [isDialog] when typed bare it opens a dialog on the computer, which the terminal answers.
 */
data class SlashCommand(
    val name: String,
    val description: String,
    val args: String?,
    val source: SlashSource,
    val isDialog: Boolean,
)
