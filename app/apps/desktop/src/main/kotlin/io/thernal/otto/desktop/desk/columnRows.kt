package io.thernal.otto.desktop.desk

/**
 * The rows the column shows, top to bottom: the open folders' agents of the computer [tab] only, no subagents; what
 * [folded] holds away is left out.
 */
internal fun columnRows(
    agents: DeskAgents,
    folded: Set<String>,
    tab: DeskComputer? = agents.tabOf(null),
): List<DeskColumnRow> = buildList {
    add(DeskColumnRow.Otto)
    agents.foldersOn(tab).forEach { folder ->
        add(DeskColumnRow.Folder(folder))
        if (folder.key !in folded) {
            folder.agents.forEach { agent -> add(DeskColumnRow.Agent(agent)) }
        }
    }
    add(DeskColumnRow.Archive)
    add(DeskColumnRow.Settings)
}
