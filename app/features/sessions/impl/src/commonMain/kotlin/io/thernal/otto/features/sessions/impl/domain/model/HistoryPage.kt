package io.thernal.otto.features.sessions.impl.domain.model

/** A page of a session's messages, the newest last; [before] is where the older ones go on, `null` at the start. */
data class HistoryPage(
    val messages: List<HistoryMessage>,
    val before: String?,
)
