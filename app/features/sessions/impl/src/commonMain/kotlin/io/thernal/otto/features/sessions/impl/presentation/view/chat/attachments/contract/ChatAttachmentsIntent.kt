package io.thernal.otto.features.sessions.impl.presentation.view.chat.attachments.contract

import io.thernal.otto.features.otto.api.domain.model.OttoSharedFile
import io.thernal.otto.features.otto.api.domain.model.OttoSharedPhoto
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAttachment

sealed interface ChatAttachmentsIntent {
    data class AddPhoto(
        val photo: OttoSharedPhoto,
    ) : ChatAttachmentsIntent

    data class AddFile(
        val file: OttoSharedFile,
    ) : ChatAttachmentsIntent

    /** One that did not go is sent again. */
    data class Retry(
        val id: String,
    ) : ChatAttachmentsIntent

    /** Taken off the message, and back off the server. */
    data class Remove(
        val id: String,
    ) : ChatAttachmentsIntent

    /** The message named them: they leave the composer and stay on the server for the computer. */
    data object Sent : ChatAttachmentsIntent

    /** A message that did not go is edited: what it carried, already on the server, comes back to the composer. */
    data class Restore(
        val items: List<ChatAttachment>,
    ) : ChatAttachmentsIntent
}
