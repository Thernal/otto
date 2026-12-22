package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadSegment

/**
 * The load: the points held of the budget ([used] and [budget] `null` while no computer says them), who holds them
 * and [idle] agents more that hold none, Otto's starts held back, each account's limits and each computer's memory.
 * [computers] names those that say their budget; [memoryUsed] is this computer's share, for the column's foot. One
 * computer's load names it by [macId].
 */
data class DeskLoad(
    val macId: String? = null,
    val used: Int? = null,
    val budget: Int? = null,
    val segments: List<DsLoadSegment> = emptyList(),
    val holders: List<DeskLoadHolder> = emptyList(),
    val idle: Int = 0,
    val queue: List<DeskLoadQueued> = emptyList(),
    val accounts: List<DeskAccountLoad> = emptyList(),
    val memories: List<DeskMemory> = emptyList(),
    val computers: String = "",
    val memoryUsed: Int? = null,
)

/** "6 of 8", or a dash while no computer says its budget. */
internal fun DeskLoad.words(): String = if (budget == null) "—" else "${used ?: 0} of $budget"
