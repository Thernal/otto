package io.thernal.otto.desktop.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.core.designsystem.components.ot.OtToast
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.desktop.board.BoardState
import io.thernal.otto.desktop.desk.DeskEntry
import io.thernal.otto.desktop.reply.Replies
import io.thernal.otto.desktop.swipe.PageSwipe
import io.thernal.otto.desktop.swipe.SwipeFrame
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.event.KeyEvent
import kotlinx.coroutines.delay

/**
 * The window: the left column, the page in the middle, the computers and accounts at the right. [boardState] is what
 * the daemon says; [command] runs a session command through it. [keys] is what a key does here, for the menu bar and the
 * tray, with the application's own [windowEntries] after the window's. [tabs] is what agents ask of its terminals,
 * [swipe] the trackpad's way back and forward over the page; [settings] is drawn as the Settings page.
 */
@Composable
fun HomeWindow(
    boardState: BoardState,
    command: suspend (String, Map<String, String>) -> CommandResult,
    modifier: Modifier = Modifier,
    state: HomeState = remember { HomeState() },
    startsTerminals: Boolean = true,
    keys: HomeKeys = remember { HomeKeys() },
    windowEntries: List<DeskEntry> = emptyList(),
    hold: CommandHold = remember { CommandHold() },
    tabs: WindowTabs? = null,
    swipe: PageSwipe = remember { PageSwipe() },
    settings: @Composable () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isMac = remember { System.getProperty("os.name").orEmpty().startsWith("Mac") }
    val controller = remember { HomeController(scope, state, command).also(HomeController::start) }
    val replies = remember { Replies(scope, state, command) }
    val colors = OtTheme.colors
    val terminals = remember { TermHost(colors = { colors }, onEnd = { key -> state.dropShell(key) }, canStart = startsTerminals) }
    DisposableEffect(Unit) { onDispose { terminals.closeAll() } }
    SideEffect { terminals.textSize = state.textSize }
    val nowMs by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(TICK_MS)
            value = System.currentTimeMillis()
        }
    }
    val here by produceState(HereMeters.cpu() to HereMeters.storage()) {
        while (true) {
            delay(HERE_EVERY_MS)
            value = HereMeters.cpu() to HereMeters.storage()
        }
    }
    val data = remember(boardState, nowMs, state.shells.toMap(), state.opened.toMap(), state.seen, here, state.names.toMap(), state.hidden, state.read, state.later) {
        boardState.board.toHome(
            hereMacId = boardState.macId,
            isConnected = boardState.isConnected,
            nowMs = nowMs,
            shells = state.shells,
            opened = state.opened,
            seen = state.seen,
            names = state.names,
            hidden = state.hidden,
            read = state.read,
            later = state.later,
        ).let { home ->
            home.copy(computers = home.computers.map { if (it.isHere) it.copy(cpu = here.first, storage = here.second) else it })
        }
    }
    LaunchedEffect(data, state.names.toMap()) { controller.handNames(data.groups.flatMap { it.terms + it.hiddenTerms }) }
    val shown by rememberUpdatedState(data)
    LaunchedEffect(tabs) {
        tabs?.orders?.collect { order -> tabs.onDone(order, takeOrder(order, shown, state, terminals, tabs.toFront)) }
    }
    // The agent just started: its terminal takes the page once the board has it, unless the owner went elsewhere.
    LaunchedEffect(data, state.awaited) {
        val term = data.term(state.awaited) ?: return@LaunchedEffect
        val group = data.groupOf(term.key) ?: return@LaunchedEffect
        state.awaited = null
        if (state.page == HomePage.NewAgent || state.page == HomePage.Group(group.key)) openTerm(state, group, term)
    }
    val entries = homeEntries(data, state, terminals, replies) + windowEntries
    SideEffect { keys.update(entries) }
    WindowKeys(state, keys, hold, onBack = {
        val term = (state.page as? HomePage.Group)?.let { shown.group(it.key) }?.let { shownTab(it, state) }
        if (state.shownReply != null && term != null) replies.escape(term) else state.back(shown::has)
    })
    KeyHintsOnHold(hold, isOff = state.isBusyWithKeys)
    // A closed tab is forgotten once no computer runs its agent; only while the daemon answers, so a gap forgets nothing.
    LaunchedEffect(data.groups.flatMap { g -> g.terms.map { it.key } + g.hiddenTerms.map { it.key } }.toSet(), boardState.isConnected) {
        if (boardState.isConnected && data.groups.isNotEmpty()) state.keepHidden(data.groups.flatMap { g -> g.hiddenTerms.map { it.key } }.toSet())
    }
    SideEffect { controller.livePaths = data.groups.flatMap { g -> g.terms.mapNotNull { it.cwd } }.toSet() }
    // A terminal whose tab is gone ends: an agent closed elsewhere, a shell closed here.
    LaunchedEffect(data.groups.flatMap { g -> g.terms.map { it.key } }.toSet()) {
        terminals.retain(data.groups.flatMap { g -> g.terms.map { it.key } }.toSet() + OTTO_KEY)
    }
    Box(
        modifier
            .fillMaxSize()
            .background(colors.background02)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press) {
                            event.changes.firstOrNull()?.position?.let { state.pointer = IntOffset(it.x.toInt(), it.y.toInt()) }
                            hold.use()
                            state.isShiftPress = event.keyboardModifiers.isShiftPressed
                            state.isCommandPress = if (isMac) event.keyboardModifiers.isMetaPressed else event.keyboardModifiers.isCtrlPressed
                        }
                    }
                }
            },
    ) {
        Row(Modifier.fillMaxSize()) {
            SideColumn(data, state, controller, nowMs)
            DragRule(
                onDrag = { delta -> state.sideWidth = (state.sideWidth + with(density) { delta.toDp() }).coerceIn(SIDE_LEAST, SIDE_MOST) },
                line = Alignment.CenterStart,
                onDone = state::saveSizes,
            )
            SwipeFrame(
                swipe = swipe,
                canGoBack = !state.isBusyWithKeys && state.canGoBack(data::has),
                canGoForward = !state.isBusyWithKeys && state.canGoForward(data::has),
                onGo = { isBack -> if (isBack) state.back(shown::has) else state.forward(shown::has) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                when (val page = state.page) {
                    HomePage.Otto -> OttoPage(state, terminals)
                    HomePage.Trees -> TreesPage(controller, data, state)
                    HomePage.NewAgent -> NewAgentPage(data, state, controller)
                    HomePage.Settings -> settings()
                    is HomePage.Look -> data.looks.firstOrNull { it.key == page.key }?.let { LookPage(it, data, state) } ?: OttoPage(state, terminals)
                    is HomePage.Group -> data.group(page.key)?.let { GroupPage(it, data, state, terminals, replies) } ?: OttoPage(state, terminals)
                }
            }
            AnimatedVisibility(
                visible = state.isStatsShown,
                enter = expandHorizontally(tween(PANE_MS), expandFrom = Alignment.Start) + fadeIn(tween(PANE_MS)),
                exit = shrinkHorizontally(tween(PANE_MS), shrinkTowards = Alignment.Start) + fadeOut(tween(PANE_MS)),
            ) {
                Row(Modifier.fillMaxHeight()) {
                    DragRule(
                        onDrag = { delta -> state.statsWidth = (state.statsWidth - with(density) { delta.toDp() }).coerceIn(STATS_LEAST, STATS_MOST) },
                        line = Alignment.CenterEnd,
                        onDone = state::saveSizes,
                    )
                    StatsColumn(data, nowMs, Modifier.width(state.statsWidth))
                }
            }
        }
        HomeMenus(data, state, controller, terminals, nowMs)
        state.closeAsk?.let { ask ->
            CloseDialog(
                ask,
                onCloseTabs = { hideTabs(ask.terms, state, terminals) },
                onArchive = { archiveTerms(ask.terms, state, terminals, controller) },
                onCancel = { state.closeAsk = null },
            )
        }
        val toast = state.toast
        if (toast != null) {
            OtToast(
                toast.text,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = OtSpace.s24),
                onUndo = toast.undo?.let { undo -> { undo(); state.toast = null } },
            )
            LaunchedEffect(toast.id) {
                delay(TOAST_MS)
                if (state.toast?.id == toast.id) state.toast = null
            }
        }
    }
}

/**
 * The window's own keys, read before the terminal's (a terminal has the keyboard most of the time, and the window's
 * own key handling never hears its keys): the [keys]' chords, unless a menu, a dialog or a name being written has them;
 * Esc lets the picked rows go, else leaves a page that is no terminal for the one before it.
 */
@Composable
private fun WindowKeys(state: HomeState, keys: HomeKeys, hold: CommandHold, onBack: () -> Unit) {
    val back by rememberUpdatedState(onBack)
    DisposableEffect(state, keys, hold) {
        // What a taken press types (⌃1 types a 1) is not the terminal's either.
        var isTaken = false
        val dispatcher = KeyEventDispatcher { event ->
            hold.hear(event)
            if (event.id == KeyEvent.KEY_TYPED) return@KeyEventDispatcher isTaken
            if (event.id != KeyEvent.KEY_PRESSED) return@KeyEventDispatcher false
            isTaken = false
            if (event.keyCode == KeyEvent.VK_ESCAPE && state.picked.isNotEmpty() && state.menu == null) {
                state.picked = emptyList()
                return@KeyEventDispatcher false
            }
            if (state.isBusyWithKeys) return@KeyEventDispatcher false
            if (event.keyCode == KeyEvent.VK_ESCAPE && event.modifiersEx == 0 && state.isPageLeft) {
                isTaken = true
                back()
                return@KeyEventDispatcher true
            }
            val entry = keys.pressed { chord -> chord.isPressedBy(event) } ?: return@KeyEventDispatcher false
            isTaken = true
            entry.run()
            true
        }
        val focus = KeyboardFocusManager.getCurrentKeyboardFocusManager()
        focus.addKeyEventDispatcher(dispatcher)
        onDispose { focus.removeKeyEventDispatcher(dispatcher) }
    }
}

private val SIDE_LEAST = 200.dp
private val SIDE_MOST = 520.dp
private val STATS_LEAST = 220.dp
private val STATS_MOST = 520.dp
private const val PANE_MS = 200
private const val TICK_MS = 15_000L
private const val HERE_EVERY_MS = 5_000L
private const val TOAST_MS = 5_000L
