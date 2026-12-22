package io.thernal.otto.features.otto.impl.domain.model

/**
 * One computer's Otto, a manager the owner talks to: [computer] the name of the computer it runs on, [lastLine] its
 * last word, [waiting] how many of its chats wait on the owner — a question with keys as the newest word — and
 * [isCurrent] the one the chat is with.
 */
data class OttoManager(
    val macId: String,
    val computer: String,
    val state: OttoAssistantState,
    val lastLine: String?,
    val updatedAt: Long,
    val waiting: Int,
    val isCurrent: Boolean,
)
