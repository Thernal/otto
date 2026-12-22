package io.thernal.otto.features.sessions.impl.presentation.view.chat.contract

import io.thernal.otto.core.presentation.api.string.UiString

sealed interface ChatEffect {
    data class Message(
        val text: UiString,
    ) : ChatEffect

    /** The agent is closed: its chat is left. */
    data object Closed : ChatEffect

    /** The work goes on in [sessionId]: that chat takes this one's place. */
    data class Moved(
        val sessionId: String,
    ) : ChatEffect
}
