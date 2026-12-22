package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.state.DsState

/**
 * A repo on one computer with the agents in it; [computer] names it when there is more than one. [name] is the one
 * this desktop gave it, else [repoName], the computer's.
 */
data class DeskFolder(
    val key: String,
    val name: String,
    val path: String,
    val agents: List<DeskAgentItem>,
    val computer: String? = null,
    val isOffline: Boolean = false,
    val repoName: String = name,
) {
    /** The computer the folder is on. */
    val macId: String? get() = agents.firstOrNull()?.ref?.macId

    /** Every agent in the folder, the subagents too, which the column does not list. */
    val all: List<DeskAgentItem> get() = agents.flatMap { agent -> listOf(agent) + agent.children }

    /**
     * What its agents do together, the subagents too: what waits for the owner first (a failure after the rest), then
     * one finished the owner has not looked at, then one at work, then a result, else stopped. Offline, it is said as
     * such.
     */
    val state: DsState?
        get() {
            val states = all.map { it.state }.toSet()
            return when {
                isOffline -> DsState.Offline
                states.isEmpty() -> null
                DsState.Needs in states -> DsState.Needs
                DsState.Failed in states -> DsState.Failed
                DsState.Finished in states -> DsState.Finished
                DsState.Working in states -> DsState.Working
                DsState.Pending in states -> DsState.Pending
                DsState.Done in states -> DsState.Done
                else -> DsState.Idle
            }
        }
}

/** The folders with the names this desktop gave them ([names], by key), in the column's order: a name moves none. */
internal fun DeskAgents.named(names: Map<String, String>): DeskAgents {
    if (names.isEmpty()) {
        return this
    }
    val folders = folders.map { folder -> names[folder.key]?.let { name -> folder.copy(name = name) } ?: folder }
    return copy(folders = folders)
}
