package io.thernal.otto.features.sessions.impl.domain.model

/** The last lines a session's program wrote, its screen at the end, with their colours, [cols] wide. */
data class ScreenPast(
    val text: String,
    val cols: Int,
)
