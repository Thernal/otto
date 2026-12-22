package io.thernal.otto.features.sessions.api.domain.model

/** Who holds a slot: the task of the session that took it, if any, and the project it works in (or `terminal`). */
data class ResourceHolder(
    val taskId: String?,
    val label: String,
)
