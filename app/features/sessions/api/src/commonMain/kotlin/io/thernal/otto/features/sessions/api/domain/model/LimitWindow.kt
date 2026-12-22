package io.thernal.otto.features.sessions.api.domain.model

/** [usedPercentage]: a whole 0–100. */
data class LimitWindow(
    val usedPercentage: Int,
    val resetsAt: Long,
)
