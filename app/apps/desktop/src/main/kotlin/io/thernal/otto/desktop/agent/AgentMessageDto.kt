package io.thernal.otto.desktop.agent

import kotlinx.serialization.Serializable

/**
 * One message of an agent's transcript: `role` is `user`, `assistant` or `tool`; [via] is `otto` or `direct` for the
 * owner's words, from a daemon that says how they came.
 */
@Serializable
data class AgentMessageDto(
    val id: String,
    val role: String,
    val text: String,
    val at: Long,
    val via: String? = null,
)
