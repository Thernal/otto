package io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper

import io.thernal.otto.core.designsystem.components.thread.ThreadPiece
import io.thernal.otto.core.designsystem.components.thread.foldSteps
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatMessageItem
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatRole

/** The messages, oldest first, with each run of tool calls folded: every word of the owner's and Claude's in sight. */
internal fun List<ChatMessageItem>.toChatPieces(): List<ThreadPiece<ChatMessageItem>> {
    return foldSteps(
        isStep = { message -> message.role == ChatRole.Tool },
        keyOf = { message -> message.id },
    )
}
