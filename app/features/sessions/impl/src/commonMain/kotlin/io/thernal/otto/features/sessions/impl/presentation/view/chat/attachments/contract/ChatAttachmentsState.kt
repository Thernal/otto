package io.thernal.otto.features.sessions.impl.presentation.view.chat.attachments.contract

import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAttachment
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** The photos and files on the agent's next message, in the order they were chosen. */
data class ChatAttachmentsState(
    val items: ImmutableList<ChatAttachment> = persistentListOf(),
) {
    /** One still goes up, or did not: the message waits for it. */
    val isPending: Boolean get() = items.any { item -> item.uploadId == null }

    /** What the message names, once every one is up. */
    val uploadIds: List<String> get() = items.mapNotNull { item -> item.uploadId }
}

/** As many photos and files as go on one message, as in Otto's chat. */
const val CHAT_ATTACHMENTS = 4
