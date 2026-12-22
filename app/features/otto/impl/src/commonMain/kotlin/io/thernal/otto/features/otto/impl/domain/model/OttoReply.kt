package io.thernal.otto.features.otto.impl.domain.model

/** The message an owner's message answers: its id in Otto's archive, the words quoted, who wrote it and its task. */
data class OttoReply(
    val messageId: String,
    val text: String,
    val author: OttoReplyAuthor,
    val taskId: String?,
)
