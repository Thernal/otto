package io.thernal.otto.features.sessions.impl.presentation.view.load.model

/**
 * The day's share of what is left of the week: [allowance] a whole percent of the week, over [daysLeft] days counted
 * from the day's start; [used], how much of it is spent, may pass 100.
 */
data class LoadToday(
    val used: Int,
    val allowance: Int,
    val daysLeft: Int,
)
