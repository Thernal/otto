package io.thernal.otto.features.sessions.impl.presentation.view.chat.attachments.contract

import io.thernal.otto.core.presentation.api.string.UiString

sealed interface ChatAttachmentsEffect {
    /** Why a photo or a file was not put on the message, or did not go. */
    data class Refused(
        val reason: UiString,
    ) : ChatAttachmentsEffect
}
