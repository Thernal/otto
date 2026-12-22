package io.thernal.otto.features.sessions.api.domain.model

/** [day]: where [sevenDay] stood when the day began; `null` from a daemon older than it. */
data class AccountLimits(
    val accountId: String,
    val fiveHour: LimitWindow?,
    val sevenDay: LimitWindow?,
    val day: LimitDay?,
    val updatedAt: Long,
)
