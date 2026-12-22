package io.thernal.otto.features.sessions.impl.presentation.view.chat.agent.contract

import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatConfirm

sealed interface AgentIntent {
    data object ShowInfo : AgentIntent

    data object HideInfo : AgentIntent

    data object ShowSubagents : AgentIntent

    data object HideSubagents : AgentIntent

    data class Toggle(
        val point: String,
    ) : AgentIntent

    data class Ask(
        val confirm: ChatConfirm,
    ) : AgentIntent

    /** While closing is asked about: whether the agents it started close with it. */
    data class ChooseChildren(
        val isClosing: Boolean,
    ) : AgentIntent

    /** Moves its work to [account]. */
    data class Move(
        val account: String,
    ) : AgentIntent

    data object Confirm : AgentIntent

    data object Dismiss : AgentIntent
}
