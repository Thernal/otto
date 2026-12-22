package io.thernal.otto.desktop.desk

/**
 * The day's share of what is left of the week: [allowance] a whole percent of the week, over [daysLeft] days counted
 * from the day's start; [used], how much of it is spent, may pass 100.
 */
data class DeskLoadToday(
    val used: Int,
    val allowance: Int,
    val daysLeft: Int,
)
