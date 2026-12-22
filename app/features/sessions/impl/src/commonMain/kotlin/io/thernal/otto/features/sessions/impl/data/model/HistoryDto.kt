package io.thernal.otto.features.sessions.impl.data.model

import kotlinx.serialization.Serializable

/**
 * The `history` command's output: `before` is the page's first message when older ones are left; `after`, the message
 * the page follows when it was asked for what came after it, absent when it is the newest page instead.
 */
@Serializable
data class HistoryDto(
    val messages: List<HistoryMessageDto>,
    val before: String? = null,
    val after: String? = null,
)
