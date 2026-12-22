package io.thernal.otto.desktop.agent

import kotlinx.serialization.Serializable

/** The `history` command's output: [before] names the next, older page. */
@Serializable
data class AgentHistoryDto(
    val messages: List<AgentMessageDto>,
    val before: String? = null,
)
