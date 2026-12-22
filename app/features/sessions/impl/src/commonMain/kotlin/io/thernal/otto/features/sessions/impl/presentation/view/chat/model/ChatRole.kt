package io.thernal.otto.features.sessions.impl.presentation.view.chat.model

enum class ChatRole {
    User,
    Assistant,
    Tool,

    /** What a slash command printed. */
    Command,
}
