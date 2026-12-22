package io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract

import io.thernal.otto.core.presentation.api.string.UiString

sealed interface NewAgentEffect {
    /** Whoever holds the phone is checked before something starts on [computer]. */
    data class Check(
        val computer: String,
    ) : NewAgentEffect

    /** The agent is open: its chat takes this one's place. */
    data class Opened(
        val macId: String,
        val sessionId: String,
    ) : NewAgentEffect

    /** The computer opened it and did not say which it is: the chat is left. */
    data object Left : NewAgentEffect

    data class Failed(
        val reason: UiString,
    ) : NewAgentEffect
}
