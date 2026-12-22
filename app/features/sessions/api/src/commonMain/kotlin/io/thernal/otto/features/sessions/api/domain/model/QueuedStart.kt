package io.thernal.otto.features.sessions.api.domain.model

/** A start held back; [startsAt], for a budget wait, is the points held at or under which it starts. */
data class QueuedStart(
    val name: String,
    val model: String?,
    val repo: String?,
    val parentName: String?,
    val wait: QueueWait?,
    val startsAt: Int?,
)
