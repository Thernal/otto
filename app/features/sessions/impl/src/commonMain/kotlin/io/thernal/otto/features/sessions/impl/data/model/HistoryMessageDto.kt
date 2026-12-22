package io.thernal.otto.features.sessions.impl.data.model

import kotlinx.serialization.Serializable

/**
 * `role`: `user`, `assistant`, `tool` or `command`, kept a string so a new one is skipped rather than refused. `via`: `otto` or
 * `direct` on a user's message, who typed it.
 */
@Serializable
data class HistoryMessageDto(
    val id: String,
    val role: String,
    val text: String,
    val at: Long,
    val via: String? = null,
)
