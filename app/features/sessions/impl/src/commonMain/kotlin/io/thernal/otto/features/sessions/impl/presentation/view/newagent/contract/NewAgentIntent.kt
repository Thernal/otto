package io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract

import io.thernal.otto.features.sessions.impl.presentation.view.newagent.folder.contract.NewAgentFoldersIntent
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentOption

sealed interface NewAgentIntent {
    data class Draft(
        val text: String,
    ) : NewAgentIntent

    data class Branch(
        val name: String,
    ) : NewAgentIntent

    /** Shows [option]'s choices, or puts them away when they are shown. */
    data class Open(
        val option: NewAgentOption,
    ) : NewAgentIntent

    /** The choice at [index] of the open option. */
    data class Choose(
        val index: Int,
    ) : NewAgentIntent

    /** Looks for a folder on the chosen computer. */
    data object Browse : NewAgentIntent

    data class Folders(
        val intent: NewAgentFoldersIntent,
    ) : NewAgentIntent

    data object Dismiss : NewAgentIntent

    data object Retry : NewAgentIntent

    /** Asks to start: the owner is checked first. */
    data object Start : NewAgentIntent

    /** The owner is who they say: the agent is opened. */
    data object Confirmed : NewAgentIntent
}
