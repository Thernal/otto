package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.state.DsState

/** The agents side of the window: the folders, who needs the owner, the computers that stopped reporting, the load. */
data class DeskAgents(
    val folders: List<DeskFolder> = emptyList(),
    /** The agents that wait for the owner on a computer that reports, the longest waiting first. */
    val needs: List<DeskAgentRef> = emptyList(),
    /** What says each computer that stopped reporting, by name and since when. */
    val offline: List<String> = emptyList(),
    /** Every computer's load together. */
    val load: DeskLoad = DeskLoad(),
    /** Each computer's load that says its budget, by name. */
    val loads: List<DeskLoad> = emptyList(),
    val agreements: DeskAgreements = DeskAgreements(),
    /** Where an agent can open, this computer first. */
    val computers: List<DeskComputer> = emptyList(),
    /** The closed chats; `null` while the daemon sends none. */
    /** Every computer's closed agents. */
    val closed: List<DeskClosed> = emptyList(),
) {
    /** Every agent, the subagents too, in the order the column lists them. */
    val all: List<DeskAgentItem> get() = folders.flatMap { folder -> folder.all }

    /** The agents the column lists: those no agent started, in its order. */
    val listed: List<DeskAgentItem> get() = folders.flatMap { folder -> folder.agents }

    /** The computers as tabs: those that report first, the others last. */
    val tabs: List<DeskComputer> get() = computers.sortedBy { !it.isOnline }

    /** The load of computer [id], else the first that says its budget, else all of them. */
    fun loadOf(id: String?): DeskLoad = loads.firstOrNull { it.macId == id } ?: loads.firstOrNull() ?: load

    /** The tab [id] names, else the first. */
    fun tabOf(id: String?): DeskComputer? = tabs.firstOrNull { it.id == id } ?: tabs.firstOrNull()

    /** The folders on the computer of [tab]; all of them while no computer is known. */
    fun foldersOn(tab: DeskComputer?): List<DeskFolder> =
        if (tab == null) folders else folders.filter { it.macId == tab.id }

    /** How many wait for the owner on [macId], the subagents too. */
    fun waitingOn(macId: String): Int = needs.count { it.macId == macId }

    fun agent(ref: DeskAgentRef): DeskAgentItem? = all.firstOrNull { item -> item.ref == ref }

    /** The folder [ref]'s agent is in. */
    fun folderOf(ref: DeskAgentRef): DeskFolder? = folders.firstOrNull { folder -> folder.all.any { it.ref == ref } }

    /** The agent that started [ref]'s. */
    fun parentOf(ref: DeskAgentRef): DeskAgentItem? = agent(ref)?.parent?.let { agent(it) }

    /** The agents [ref]'s started itself, waiting first, then working, idle and done. */
    fun subagentsOf(ref: DeskAgentRef): List<DeskAgentItem> =
        all.filter { it.parent == ref }.sortedBy { it.rank() }

    /** The agent no other started, that [ref] is under (itself when none); a chain that loops ends where it began. */
    fun rootOf(ref: DeskAgentRef): DeskAgentRef {
        val seen = mutableSetOf(ref)
        var current = ref
        while (true) {
            val parent = agent(current)?.parent ?: return current
            if (!seen.add(parent)) {
                return ref
            }
            current = parent
        }
    }
}

private fun DeskAgentItem.rank(): Int = when (state) {
    DsState.Needs, DsState.Failed -> 0
    DsState.Finished, DsState.Working, DsState.Pending, DsState.Queued -> 1
    DsState.Idle, DsState.Stopped, DsState.Offline -> 2
    DsState.Done -> 3
}
