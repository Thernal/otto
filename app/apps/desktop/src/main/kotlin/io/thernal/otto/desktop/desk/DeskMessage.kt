package io.thernal.otto.desktop.desk

import io.thernal.otto.core.daemon.ChatReplyTo
import io.thernal.otto.core.protocol.ChatAttachment
import io.thernal.otto.core.protocol.ChatFileDto

/** One line of the chat as it is drawn: the owner's, Otto's or an event of the daemon's. */
data class DeskMessage(
    val id: String,
    val kind: DeskMessageKind,
    val text: String,
    val time: String,
    val taskId: String?,
    /** Otto's latest question of a task that waits, answered by yes or no. */
    val isYesNo: Boolean = false,
    /** The files the owner sent with it; [text] is the words alone. */
    val attachments: List<ChatAttachment> = emptyList(),
    /** The file Otto or a worker hands the owner; the line is its card. */
    val file: ChatFileDto? = null,
    /** The message the owner's line answers, or the part of it they quoted. */
    val replyTo: ChatReplyTo? = null,
)
