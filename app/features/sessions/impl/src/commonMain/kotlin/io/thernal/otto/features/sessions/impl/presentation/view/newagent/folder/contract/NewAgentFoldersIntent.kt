package io.thernal.otto.features.sessions.impl.presentation.view.newagent.folder.contract

sealed interface NewAgentFoldersIntent {
    /** Looks through [macId]'s folders, from its home folder. */
    data class Open(
        val macId: String,
    ) : NewAgentFoldersIntent

    /** Into the folder [name] of the one shown. */
    data class Enter(
        val name: String,
    ) : NewAgentFoldersIntent

    /** Out of the folder shown; out of the look when it is the top. */
    data object Up : NewAgentFoldersIntent

    data object Retry : NewAgentFoldersIntent

    data class Name(
        val text: String,
    ) : NewAgentFoldersIntent

    /** The agent works in the folder shown. */
    data object Choose : NewAgentFoldersIntent

    /** The agent works in a new folder in the one shown. */
    data object Create : NewAgentFoldersIntent

    data object Close : NewAgentFoldersIntent
}
