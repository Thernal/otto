package io.thernal.otto.features.sessions.impl.presentation.view.chat.agent.contract

import io.thernal.otto.core.presentation.api.string.UiString

sealed interface AgentEffect {
    data object Cleared : AgentEffect

    data object Closed : AgentEffect

    /** Its work goes on in [sessionId], under another account. */
    data class Moved(
        val sessionId: String,
    ) : AgentEffect

    data class Failed(
        val reason: UiString,
    ) : AgentEffect
}
