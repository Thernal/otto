package io.thernal.otto.core.protocol

import kotlinx.serialization.Serializable

/** `replies`: what an agent said, whole, the oldest first. */
@Serializable
data class RepliesDto(
    val messages: List<Message> = emptyList(),
) {
    @Serializable
    data class Message(
        val id: String,
        val text: String,
    )
}
