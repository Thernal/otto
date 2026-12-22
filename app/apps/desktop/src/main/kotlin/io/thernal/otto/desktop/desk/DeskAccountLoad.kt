package io.thernal.otto.desktop.desk

/** An account's five hours, week and day; all `null` until a statusline of the account reported them. */
data class DeskAccountLoad(
    val alias: String,
    val fiveHour: DeskLoadWindow? = null,
    val week: DeskLoadWindow? = null,
    val today: DeskLoadToday? = null,
)
