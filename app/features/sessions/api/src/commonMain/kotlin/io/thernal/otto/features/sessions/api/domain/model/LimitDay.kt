package io.thernal.otto.features.sessions.api.domain.model

/** The start of a day on the computer that reported it and the week's use then, [weekUsed] a whole 0–100. */
data class LimitDay(
    val startedAt: Long,
    val weekUsed: Int,
)
