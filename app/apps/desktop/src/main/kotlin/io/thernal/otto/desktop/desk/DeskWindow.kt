package io.thernal.otto.desktop.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PanelLeft
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.foundation.color.DEFAULT_ACCENT_HUE
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsThemeProvider
import io.thernal.otto.desktop.Outcome
import io.thernal.otto.desktop.layout.DeskLayout
import io.thernal.otto.desktop.layout.DeskPanes
import io.thernal.otto.desktop.layout.MemoryLayoutStore
import kotlinx.coroutines.launch

/**
 * The window: from 840 dp wide the column of agents and the main area, and below that one of the two. The main
 * area shows Otto's chat, or another page under a head that leads back to Otto. The column's width is [layout]'s,
 * fitted so that the main area keeps its share. The window opens on Otto's chat.
 */
@Composable
fun DeskWindow(
    desk: DeskState,
    page: DeskPage,
    messages: List<DeskMessage>,
    problem: String?,
    actions: DeskActions,
    modifier: Modifier = Modifier,
    isDark: Boolean = isSystemInDarkTheme(),
    accentHue: Int = DEFAULT_ACCENT_HUE,
    layout: DeskLayout = remember { DeskLayout(MemoryLayoutStore()) },
    ui: DeskUi = remember { DeskUi() },
    entries: List<DeskEntry> = emptyList(),
) {
    DsThemeProvider(isDark = isDark, accentHue = accentHue, textFont = DeskFont, isFlat = true) {
        val scope = rememberCoroutineScope()
        // A key, a menu or the palette that asks for a chat brings the chat page.
        val navigator = DeskNavigator(desk.agents, page, actions, layout, ui)
        LaunchedEffect(ui.chatRequests) {
            if (ui.chatRequests > 0) {
                actions.onPage(DeskPage.Chat)
            }
        }
        Box(
            modifier = modifier.fillMaxSize().onKeyEvent { event ->
                val isBack = event.type == KeyEventType.KeyDown && event.key == Key.Escape && !ui.isPaletteOpen
                isBack && goBack(page, ui, actions, navigator)
            },
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize().background(DsTheme.colors.background01)) {
                val isNarrow = maxWidth < DsTheme.frame.expanded
                LaunchedEffect(isNarrow) { ui.isNarrow = isNarrow }
                if (isNarrow) {
                    NarrowWindow(desk, page, messages, problem, actions, layout, ui, navigator)
                } else {
                    WideWindow(desk, page, messages, problem, actions, layout, ui, navigator, maxWidth)
                }
            }
            ui.renaming?.let { key -> desk.agents.folders.firstOrNull { it.key == key } }?.let { folder ->
                DeskFolderRenameDialog(
                    folder = folder,
                    onSave = { name ->
                        layout.renameFolder(folder.key, name)
                        ui.renaming = null
                    },
                    onDismiss = { ui.renaming = null },
                )
            }
            if (ui.isRenewAsked) {
                DeskRenewDialog(
                    onConfirm = {
                        ui.isRenewAsked = false
                        scope.launch { actions.onRenew() }
                    },
                    onDismiss = { ui.isRenewAsked = false },
                )
            }
            ui.confirm?.let { asked -> desk.agents.agent(asked.ref)?.let { it to asked.isClose } }?.let { (agent, isClose) ->
                DeskAgentConfirmDialog(
                    agent = agent,
                    isClose = isClose,
                    gitStatus = { actions.agent.onGitStatus(agent) },
                    onConfirm = { isClosingChildren ->
                        ui.confirm = null
                        val known = desk.agents.all.map { it.ref }.toSet()
                        scope.launch {
                            if (isClose) {
                                if (actions.agent.onClose(agent, isClosingChildren) is Outcome.Done) {
                                    actions.onPage(DeskPage.Chat)
                                }
                            } else {
                                ui.cleared = agent to known
                                if (actions.agent.onClear(agent) !is Outcome.Done) {
                                    ui.cleared = null
                                }
                            }
                        }
                    },
                    onDismiss = { ui.confirm = null },
                )
            }
            // A cleared agent comes back under a new session: the page follows it.
            LaunchedEffect(desk.agents) {
                val (agent, known) = ui.cleared ?: return@LaunchedEffect
                val next = desk.agents.successorOf(agent, known) ?: return@LaunchedEffect
                ui.cleared = null
                if (page == DeskPage.Agent(agent.ref)) {
                    actions.onPage(DeskPage.Agent(next.ref))
                }
            }
            ui.subagents?.let { ref -> desk.agents.agent(ref) }?.let { parent ->
                val started = desk.agents.subagentsOf(parent.ref)
                if (started.isNotEmpty()) {
                    DeskSubagentsDialog(
                        parent = parent,
                        subagents = started,
                        onOpen = navigator::openSubagent,
                        onDismiss = { ui.subagents = null },
                    )
                }
            }
            ui.info?.let { ref -> desk.agents.agent(ref) }?.let { agent ->
                DeskAgentInfoDialog(agent = agent, onDismiss = { ui.info = null })
            }
            if (ui.isPaletteOpen) {
                DeskPalette(entries = entries, onClose = { ui.isPaletteOpen = false })
            }
        }
    }
}

/** Esc: a subagent's chat goes back to its parent's; any other page goes back to Otto's chat; on the chat it gives the column the keys. */
private fun goBack(
    page: DeskPage,
    ui: DeskUi,
    actions: DeskActions,
    navigator: DeskNavigator,
): Boolean {
    // A subagent's chat goes back to its parent's, with the subagents open.
    if (navigator.backToParent()) {
        return true
    }
    if (page == DeskPage.Chat) {
        ui.focusColumn()
        return true
    }
    ui.openChat()
    actions.onPage(DeskPage.Chat)
    return true
}

@Composable
private fun WideWindow(
    desk: DeskState,
    page: DeskPage,
    messages: List<DeskMessage>,
    problem: String?,
    actions: DeskActions,
    layout: DeskLayout,
    ui: DeskUi,
    navigator: DeskNavigator,
    window: Dp,
) {
    val border = DsTheme.colors.border01
    val wanted = (layout.sidebarWidth ?: LIST_DEFAULT).coerceIn(DeskPanes.SidebarMin, DeskPanes.SidebarMax)
    val listWidth = minOf(wanted, maxOf(DeskPanes.SidebarMin, window - DeskPanes.MainMin))
    Box(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxSize()) {
            DeskColumn(
                desk = desk,
                page = page,
                layout = layout,
                ui = ui,
                navigator = navigator,
                modifier = Modifier.width(listWidth),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .drawBehind {
                        val stroke = 1.dp.toPx()
                        drawLine(border, Offset(stroke / 2, 0f), Offset(stroke / 2, size.height), stroke)
                    },
            ) {
                if (page == DeskPage.Chat) {
                    ChatPane(desk, messages, problem, actions, ui, isNarrow = false, modifier = Modifier.weight(1f))
                } else if (page is DeskPage.Agent) {
                    DeskAgentPane(desk.agents.agent(page.ref), desk.chat, actions, ui, Modifier.weight(1f), desk.agents)
                } else if (page is DeskPage.NewAgent) {
                    DeskNewAgentPane(desk.newAgent, actions.newAgent, ui, Modifier.weight(1f))
                } else {
                    PagePane(desk, page, actions, layout, ui, navigator, Modifier.weight(1f))
                }
            }
        }
        DeskSplitter(
            width = listWidth,
            sign = 1,
            onDrag = { layout.dragSidebar(maxOf(it, DeskPanes.SidebarMin), window, 0.dp) },
            onReset = layout::resetSidebar,
            modifier = Modifier.offset(x = listWidth - SPLITTER_HALF),
            onDragEnd = layout::endSidebarDrag,
        )
    }
}

private val SPLITTER_HALF = 4.dp
private val LIST_DEFAULT = 320.dp

/** Otto's chat with its head. */
@Composable
private fun ChatPane(
    desk: DeskState,
    messages: List<DeskMessage>,
    problem: String?,
    actions: DeskActions,
    ui: DeskUi,
    isNarrow: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        DeskChatHead(
            desk = desk,
            actions = actions,
            onSearch = ui::openSearch,
            onRenew = { ui.isRenewAsked = true },
        )
        DeskChatColumn(
            desk = desk,
            messages = messages,
            problem = problem,
            isSearching = ui.isSearching,
            actions = actions,
            onCloseSearch = { ui.isSearching = false },
            ui = ui,
            modifier = Modifier.weight(1f),
        )
    }
}

/** A page under its head: the page's name, and for Load the computer it shows, chosen there. */
@Composable
private fun PagePane(
    desk: DeskState,
    page: DeskPage,
    actions: DeskActions,
    layout: DeskLayout,
    ui: DeskUi,
    navigator: DeskNavigator,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        val load = desk.agents.loadOf(ui.loadComputer ?: navigator.tab?.id)
        DeskTopBar(
            title = page.title(desk),
            subtitle = when {
                page == DeskPage.Load && load.computers.isNotEmpty() -> {
                    { DeskLoadComputer(load = load, loads = desk.agents.loads, onChoose = { ui.loadComputer = it }) }
                }
                page == DeskPage.Archive && desk.agents.closed.isNotEmpty() -> {
                    { DeskHeadLine(text = "${desk.agents.closed.size} closed") }
                }
                else -> null
            },
        )
        DeskPageContent(desk, page, layout, actions, load, Modifier.weight(1f))
    }
}

@Composable
private fun NarrowWindow(
    desk: DeskState,
    page: DeskPage,
    messages: List<DeskMessage>,
    problem: String?,
    actions: DeskActions,
    layout: DeskLayout,
    ui: DeskUi,
    navigator: DeskNavigator,
) {
    if (ui.isListShown) {
        DeskColumn(desk = desk, page = page, layout = layout, ui = ui, navigator = navigator)
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        DeskListKey(onClick = { ui.isListShown = true })
        val modifier = Modifier.weight(1f)
        if (page == DeskPage.Chat) {
            ChatPane(desk, messages, problem, actions, ui, isNarrow = true, modifier = modifier)
        } else if (page is DeskPage.Agent) {
            DeskAgentPane(desk.agents.agent(page.ref), desk.chat, actions, ui, modifier, desk.agents)
        } else if (page is DeskPage.NewAgent) {
            DeskNewAgentPane(desk.newAgent, actions.newAgent, ui, modifier)
        } else {
            PagePane(desk, page, actions, layout, ui, navigator, modifier)
        }
    }
}

/** The way to the column in a narrow window. */
@Composable
private fun DeskListKey(onClick: () -> Unit) {
    DsIconButton(
        icon = Lucide.PanelLeft,
        contentDescription = "Agents",
        onClick = onClick,
        emphasis = DsButtonEmphasis.quiet,
        size = DsButtonSize.small,
        density = DsDensity.Desk,
        tooltip = "Agents",
    )
}

@Composable
private fun DeskPageContent(
    desk: DeskState,
    page: DeskPage,
    layout: DeskLayout,
    actions: DeskActions,
    load: DeskLoad,
    modifier: Modifier,
) {
    when (page) {
        DeskPage.Chat -> Unit
        is DeskPage.Agent -> Unit
        is DeskPage.NewAgent -> Unit
        DeskPage.Archive -> DeskArchivePane(desk.archive, actions, modifier)
        DeskPage.Load -> DeskLoadPane(load, desk.agents.agreements, actions.onAgree, modifier)
        DeskPage.Settings -> DeskSettingsPage(
            desk = desk,
            modifier = modifier,
            actions = actions.settings,
            extraSections = listOf(deskLayoutSection(layout)),
        )
    }
}

private fun DeskPage.title(desk: DeskState): String = when (this) {
    DeskPage.Chat -> "Otto"
    is DeskPage.Agent -> desk.agents.agent(ref)?.name ?: "Agent"
    is DeskPage.NewAgent -> "New agent"
    DeskPage.Archive -> "Archive"
    DeskPage.Load -> "Load"
    DeskPage.Settings -> "Settings"
}
