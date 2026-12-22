package io.thernal.otto.desktop.desk

import androidx.compose.ui.input.key.Key
import com.composables.icons.lucide.CircleStop
import com.composables.icons.lucide.Command
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.FolderPlus
import com.composables.icons.lucide.Eraser
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Bot
import com.composables.icons.lucide.ChevronsDownUp
import com.composables.icons.lucide.ChevronsUpDown
import com.composables.icons.lucide.Archive
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Power
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.RotateCw
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.X
import io.thernal.otto.desktop.layout.DeskLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What the registry reads and drives: the window's state, its actions and layout, and the application itself. */
class DeskContext(
    val desk: DeskState,
    val page: DeskPage,
    val actions: DeskActions,
    val layout: DeskLayout,
    val ui: DeskUi,
    val scope: CoroutineScope,
    val host: DeskHost,
)

/** The one list of everything the owner can do. The menu bar, the palette and the tray all render from it. */
fun deskEntries(context: DeskContext): List<DeskEntry> {
    return goEntries(context) +
        fileEntries(context) +
        editEntries(context) +
        agentEntries(context) +
        viewEntries(context) +
        ottoEntries(context) +
        windowEntries(context) +
        helpEntries(context)
}

private fun cmd(key: Key, isShift: Boolean = false, isAlt: Boolean = false) = DeskChord(key, isShift, isAlt)

private fun DeskContext.navigator() = DeskNavigator(desk.agents, page, actions, layout, ui)

private fun goEntries(context: DeskContext): List<DeskEntry> {
    val navigator = context.navigator()
    val agents = context.desk.agents
    val otto = DeskEntry(
        id = "go-chat",
        label = "Otto's chat",
        icon = Lucide.MessageSquare,
        group = DeskGroup.GoTo,
        menu = DeskMenu.Go,
        run = navigator::openOtto,
        chord = DeskChords.Otto,
    )
    val listed = agents.listed.zip(DeskChords.Agents).mapIndexed { index, (agent, chord) ->
        DeskEntry(
            id = "agent-${index + 2}",
            label = "${agent.name} — ${agent.repo}",
            icon = Lucide.Bot,
            group = DeskGroup.GoTo,
            menu = DeskMenu.Go,
            run = { navigator.openAgentAt(index) },
            chord = chord,
        )
    }
    val places = listOf(
        DeskEntry(
            id = "needs",
            label = "The oldest that needs you",
            icon = Lucide.CircleAlert,
            group = DeskGroup.GoTo,
            menu = DeskMenu.Go,
            run = navigator::openNeed,
            chord = DeskChords.Needs,
            isEnabled = agents.needs.isNotEmpty(),
            reason = "Nothing needs you".takeIf { agents.needs.isEmpty() },
            isDividedAbove = true,
        ),
        DeskEntry(
            id = "go-load",
            label = "Load",
            icon = Lucide.Gauge,
            group = DeskGroup.GoTo,
            menu = DeskMenu.Go,
            run = { navigator.show(DeskPage.Load) },
            chord = DeskChords.Load,
        ),
        DeskEntry(
            id = "go-archive",
            label = "Archive",
            icon = Lucide.History,
            group = DeskGroup.GoTo,
            menu = DeskMenu.Go,
            run = { navigator.show(DeskPage.Archive) },
            chord = DeskChords.Archive,
        ),
        DeskEntry(
            id = "go-settings",
            label = "Settings",
            icon = Lucide.Settings,
            group = DeskGroup.GoTo,
            menu = DeskMenu.Go,
            run = { navigator.show(DeskPage.Settings) },
            chord = DeskChords.Settings,
            isSystemKey = true,
        ),
    )
    return listOf(otto) + listed + places
}

/** What is done to agents: a new one, its facts, clearing and closing it. */
private fun agentEntries(context: DeskContext): List<DeskEntry> {
    val navigator = context.navigator()
    val ui = context.ui
    val pointed = navigator.pointedAgent
    val open = (context.page as? DeskPage.Agent)?.let { context.desk.agents.agent(it.ref) }
    val pickOne = "Open an agent first"
    return listOf(
        DeskEntry(
            id = "new-agent",
            label = "New agent",
            icon = Lucide.Plus,
            group = DeskGroup.Do,
            menu = DeskMenu.Actions,
            run = { navigator.openNewAgent() },
            chord = DeskChords.NewAgent,
        ),
        DeskEntry(
            id = "new-agent-here",
            label = "New agent in this repo",
            icon = Lucide.FolderPlus,
            group = DeskGroup.Do,
            menu = DeskMenu.Actions,
            run = { pointed?.let { navigator.openNewAgent(context.desk.agents.folderOf(it.ref)) } },
            chord = DeskChords.NewAgentHere,
            isEnabled = pointed != null,
            reason = pickOne.takeIf { pointed == null },
        ),
        DeskEntry(
            id = "agent-info",
            label = "Agent info",
            icon = Lucide.Info,
            group = DeskGroup.Do,
            menu = DeskMenu.Actions,
            run = { ui.info = pointed?.ref },
            chord = DeskChords.Info,
            isEnabled = pointed != null,
            reason = pickOne.takeIf { pointed == null },
        ),
        DeskEntry(
            id = "agent-clear",
            label = "Clear the agent…",
            icon = Lucide.Eraser,
            group = DeskGroup.Do,
            menu = DeskMenu.Actions,
            run = { open?.let { ui.confirm = DeskAgentConfirm(it.ref, isClose = false) } },
            chord = DeskChords.Clear,
            isEnabled = open != null,
            reason = pickOne.takeIf { open == null },
        ),
        DeskEntry(
            id = "agent-close",
            label = "Close the agent…",
            icon = Lucide.Archive,
            group = DeskGroup.Do,
            menu = DeskMenu.Actions,
            run = { open?.let { ui.confirm = DeskAgentConfirm(it.ref, isClose = true) } },
            chord = DeskChords.Close.takeIf { open != null },
            isEnabled = open != null,
            reason = pickOne.takeIf { open == null },
        ),
    )
}

/** The agent whose chat is open. */
private fun DeskContext.openAgent(): DeskAgentItem? = (page as? DeskPage.Agent)?.let { desk.agents.agent(it.ref) }

private fun fileEntries(context: DeskContext): List<DeskEntry> = listOf(
    DeskEntry(
        id = "close-window",
        label = "Close window",
        icon = Lucide.X,
        group = DeskGroup.Do,
        menu = DeskMenu.File,
        run = context.host.onCloseWindow,
        // With an agent open ⌘W is that agent's, as the column's keys say.
        chord = DeskChords.Close.takeIf { context.openAgent() == null },
    ),
    DeskEntry(
        id = "quit",
        label = "Quit Otto",
        icon = Lucide.Power,
        group = DeskGroup.Do,
        menu = null,
        run = context.host.onQuit,
        chord = cmd(Key.Q),
        isSystemKey = true,
    ),
)

private fun editEntries(context: DeskContext): List<DeskEntry> = listOf(
    DeskEntry(
        id = "find",
        label = "Find in chat",
        icon = Lucide.Search,
        group = DeskGroup.Do,
        menu = DeskMenu.Edit,
        run = context.ui::openSearch,
        chord = cmd(Key.F),
    ),
)

private fun viewEntries(context: DeskContext): List<DeskEntry> = listOf(
    context.navigator().let { navigator ->
        val hasFolders = context.desk.agents.foldersOn(navigator.tab).isNotEmpty()
        DeskEntry(
            id = "fold-all",
            label = if (navigator.isAnyFolderOpen) "Collapse all folders" else "Expand all folders",
            icon = if (navigator.isAnyFolderOpen) Lucide.ChevronsDownUp else Lucide.ChevronsUpDown,
            group = DeskGroup.View,
            menu = DeskMenu.View,
            run = navigator::toggleAllFolders,
            isEnabled = hasFolders,
            reason = "No folder on this computer".takeIf { !hasFolders },
        )
    },
    DeskEntry(
        id = "reset-layout",
        label = "Reset layout",
        icon = Lucide.RotateCcw,
        group = DeskGroup.View,
        menu = DeskMenu.View,
        run = context.layout::resetLayout,
        chord = cmd(Key.Zero),
    ),
)

private fun ottoEntries(context: DeskContext): List<DeskEntry> {
    val desk = context.desk
    val ui = context.ui
    val isStopOn = desk.otto.canStop && !desk.isStopping
    val open = context.openAgent()
    return listOfNotNull(
        open?.let { agent ->
            val isWorking = agent.isInTurn
            DeskEntry(
                id = "agent-stop",
                label = "Stop the agent's turn",
                icon = Lucide.CircleStop,
                group = DeskGroup.Do,
                menu = DeskMenu.Actions,
                run = { context.scope.launch { context.actions.agent.onStop(agent) } },
                chord = DeskChords.Stop,
                isEnabled = isWorking,
                reason = "It is not working".takeIf { !isWorking },
            )
        },
        DeskEntry(
            id = "stop",
            label = "Stop Otto's turn",
            icon = Lucide.CircleStop,
            group = DeskGroup.Do,
            menu = DeskMenu.Actions,
            run = { context.scope.launch { context.actions.onStop() } },
            // With an agent open the key is that agent's.
            chord = cmd(Key.Period).takeIf { context.openAgent() == null },
            isEnabled = isStopOn,
            reason = when {
                isStopOn -> null
                desk.isStopping -> "Stopping Otto's turn…"
                else -> desk.otto.stopReason
            },
        ),
        DeskEntry(
            id = "renew",
            label = "New chat — renew Otto's session…",
            icon = Lucide.RotateCw,
            group = DeskGroup.Do,
            menu = DeskMenu.Actions,
            run = { ui.isRenewAsked = true },
            isEnabled = !desk.isRenewing,
            reason = "Renewing Otto's session…".takeIf { desk.isRenewing },
        ),
    )
}

private fun windowEntries(context: DeskContext): List<DeskEntry> = listOf(
    DeskEntry(
        id = "minimise",
        label = "Minimise",
        icon = Lucide.Minus,
        group = DeskGroup.Do,
        menu = DeskMenu.Window,
        run = context.host.onMinimise,
        chord = cmd(Key.M),
    ),
)

private fun helpEntries(context: DeskContext): List<DeskEntry> = listOf(
    DeskEntry(
        id = PALETTE_ID,
        label = "Keyboard shortcuts and actions",
        icon = Lucide.Command,
        group = DeskGroup.Help,
        menu = DeskMenu.Help,
        run = { context.ui.isPaletteOpen = !context.ui.isPaletteOpen },
        chord = cmd(Key.K),
    ),
)

/** The id of the entry that opens the palette: the palette does not list it. */
const val PALETTE_ID = "palette"
