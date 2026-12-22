package io.thernal.otto.desktop.desk

import io.thernal.otto.desktop.layout.DeskLayout

/**
 * Where the column's presses and keys lead: opening a row's page, moving the cursor, folding one folder or all of
 * them, naming a folder, the oldest that needs the owner, and a subagent's chat by its ref.
 */
internal class DeskNavigator(
    private val agents: DeskAgents,
    private val page: DeskPage,
    private val actions: DeskActions,
    private val layout: DeskLayout,
    private val ui: DeskUi,
) {
    /** The computer whose tab the column shows. */
    val tab: DeskComputer? get() = agents.tabOf(ui.computer)

    private val rows: List<DeskColumnRow> get() = columnRows(agents, layout.folded, tab)

    /** The row the cursor stands on: the one moved to, else the one whose page is open. */
    val cursor: DeskColumnRow?
        get() {
            val key = ui.cursor ?: page.rowKey(agents)
            return rows.firstOrNull { it.key == key }
        }

    /** The agent the info and New agent keys are about: the cursor's, else the open page's. */
    val pointedAgent: DeskAgentItem?
        get() = (cursor as? DeskColumnRow.Agent)?.agent ?: (page as? DeskPage.Agent)?.let { agents.agent(it.ref) }

    /** Whether [ref]'s computer stopped reporting. */
    fun isOffline(ref: DeskAgentRef): Boolean = agents.folderOf(ref)?.isOffline == true

    /** Otto's chat with the composer ready. */
    fun openOtto() {
        ui.focusComposer()
    }

    /** A new agent's chat, on [folder]'s computer and in it when one is named. */
    fun openNewAgent(folder: DeskFolder? = null) {
        show(DeskPage.NewAgent(macId = folder?.all?.firstOrNull()?.ref?.macId, path = folder?.path))
    }

    /** The tab of [macId]'s computer. */
    fun selectComputer(macId: String) {
        ui.computer = macId
        ui.cursor = null
    }

    /** An agent's page (a subagent's too), on its computer's tab with the folder that holds it opened. */
    fun openAgent(ref: DeskAgentRef) {
        agents.folderOf(ref)?.let { unfold(it.key) }
        ui.computer = ref.macId
        show(DeskPage.Agent(ref))
    }

    /** The agent at [index] of the list, folded ones included; a subagent has no place in it. */
    fun openAgentAt(index: Int) {
        agents.listed.getOrNull(index)?.let { openAgent(it.ref) }
    }

    /** The subagents' dialog of [ref]'s chat, which is opened first. */
    fun openSubagents(ref: DeskAgentRef) {
        if (page != DeskPage.Agent(ref)) {
            openAgent(ref)
        }
        ui.subagents = ref
    }

    /** A subagent's chat: the dialog of its parent closes; back returns to the parent with the dialog open. */
    fun openSubagent(ref: DeskAgentRef) {
        ui.subagents = null
        openAgent(ref)
    }

    /** Back from a subagent's chat to its parent's, with the dialog open; `false` when the open page is not a subagent's. */
    fun backToParent(): Boolean {
        val open = (page as? DeskPage.Agent)?.ref ?: return false
        val parent = agents.agent(open)?.parent ?: return false
        openSubagents(parent)
        return true
    }

    /** The oldest that needs the owner; pressed again while one of them is open, the next. */
    fun openNeed() {
        val needs = agents.needs
        if (needs.isEmpty()) {
            return
        }
        val current = (page as? DeskPage.Agent)?.let { needs.indexOf(it.ref) } ?: -1
        openAgent(needs[(current + 1) % needs.size])
    }

    fun show(next: DeskPage) {
        ui.cursor = next.rowKey(agents)
        ui.isListShown = false
        ui.focusColumn()
        actions.onPage(next)
    }

    fun open(row: DeskColumnRow) {
        when (row) {
            DeskColumnRow.Otto -> openOtto()
            is DeskColumnRow.Folder -> {
                ui.cursor = row.key
                layout.toggleFold(row.key)
            }
            is DeskColumnRow.Agent -> openAgent(row.agent.ref)
            DeskColumnRow.Archive -> show(DeskPage.Archive)
            DeskColumnRow.Settings -> show(DeskPage.Settings)
        }
    }

    /** Whether a folder of the shown computer is open: the head's key then folds them all, else opens them all. */
    val isAnyFolderOpen: Boolean get() = agents.foldersOn(tab).any { it.key !in layout.folded }

    /** Folds every folder of the shown computer while one is open, else opens them all. */
    fun toggleAllFolders() {
        val keys = agents.foldersOn(tab).map { it.key }.toSet()
        if (keys.isNotEmpty()) {
            layout.setFolded(keys, isFolded = isAnyFolderOpen)
        }
    }

    /** Asks for [folder]'s new name. */
    fun renameFolder(folder: DeskFolder) {
        ui.renaming = folder.key
    }

    /** Moves the cursor [step] rows, stopping at the ends. */
    fun move(step: Int) {
        val all = rows
        val at = all.indexOfFirst { it.key == cursor?.key }
        val next = if (at < 0) 0 else (at + step).coerceIn(0, all.lastIndex)
        ui.cursor = all[next].key
    }

    /** → unfolds the cursor's folder. */
    fun unfoldCursor() {
        val key = cursor?.foldKey() ?: return
        unfold(key)
    }

    /** ← folds the cursor's folder; on an agent it goes to the folder that holds it. */
    fun foldCursor() {
        val row = cursor ?: return
        val key = row.foldKey()
        if (key != null && key !in layout.folded) {
            layout.toggleFold(key)
            ui.cursor = row.key
            return
        }
        val agent = (row as? DeskColumnRow.Agent)?.agent ?: return
        val holder = agents.folderOf(agent.ref)?.key
        ui.cursor = holder ?: row.key
    }

    private fun unfold(key: String) {
        if (key in layout.folded) {
            layout.toggleFold(key)
        }
    }

    private fun DeskColumnRow.foldKey(): String? = when (this) {
        is DeskColumnRow.Folder -> key
        else -> null
    }
}

/** The column's row that stands for this page; a subagent's chat stands on the row of the agent it is under. */
internal fun DeskPage.rowKey(agents: DeskAgents = DeskAgents()): String = when (this) {
    DeskPage.Chat -> DeskColumnRow.Otto.key
    is DeskPage.Agent -> agents.rootOf(ref).key
    // No row of the column stands for a new agent.
    is DeskPage.NewAgent -> "new-agent"
    DeskPage.Archive -> DeskColumnRow.Archive.key
    // The load has no row; its key is the computer line's.
    DeskPage.Load -> "load"
    DeskPage.Settings -> DeskColumnRow.Settings.key
}
