package io.thernal.otto.features.sessions.impl.domain.model

enum class HistoryRole {
    User,
    Assistant,
    Tool,

    /** What a slash command printed. */
    Command,
}
