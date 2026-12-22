package io.thernal.otto.desktop.desk

/** The question asked before an agent is cleared or closed. */
data class DeskAgentConfirm(
    val ref: DeskAgentRef,
    val isClose: Boolean,
)
