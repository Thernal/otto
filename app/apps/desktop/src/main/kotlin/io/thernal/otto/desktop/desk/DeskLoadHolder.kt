package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.state.DsState

/** An agent's share of the budget: [detail] is its repo and why, [isReported] when it said so itself. */
data class DeskLoadHolder(
    val name: String,
    val points: Int,
    val state: DsState,
    val stateWord: String,
    val detail: String,
    val isReported: Boolean,
)
