package io.thernal.otto.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.LocalWindowExceptionHandlerFactory
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.core.daemon.HostOs
import io.thernal.otto.core.designsystem.foundation.ot.OtDevice
import io.thernal.otto.core.designsystem.foundation.ot.OtThemeProvider
import io.thernal.otto.desktop.agent.AgentChatModel
import io.thernal.otto.desktop.agent.ArchiveModel
import io.thernal.otto.desktop.agent.NewAgentModel
import io.thernal.otto.desktop.board.BoardModel
import io.thernal.otto.desktop.board.BoardSource
import io.thernal.otto.desktop.desk.DeskActions
import io.thernal.otto.desktop.desk.DeskAgentActions
import io.thernal.otto.desktop.desk.DeskArchiveActions
import io.thernal.otto.desktop.desk.DeskContext
import io.thernal.otto.desktop.desk.DeskHost
import io.thernal.otto.desktop.desk.DeskMenuBar
import io.thernal.otto.desktop.desk.DeskNewAgentActions
import io.thernal.otto.desktop.desk.DeskPage
import io.thernal.otto.desktop.desk.DeskRemoteGate
import io.thernal.otto.desktop.desk.DeskSettingsActions
import io.thernal.otto.desktop.desk.DeskUi
import io.thernal.otto.desktop.desk.DeskWelcome
import io.thernal.otto.desktop.desk.DeskWindow
import io.thernal.otto.desktop.desk.deskEntries
import io.thernal.otto.desktop.desk.deskShortcut
import io.thernal.otto.desktop.desk.marked
import io.thernal.otto.desktop.desk.named
import io.thernal.otto.desktop.desk.toDesk
import io.thernal.otto.desktop.desk.toMessages
import io.thernal.otto.desktop.home.DeskOverlays
import io.thernal.otto.desktop.home.HomeChords
import io.thernal.otto.desktop.home.HomeKeys
import io.thernal.otto.desktop.home.HomeWindow
import io.thernal.otto.desktop.home.WindowTabs
import io.thernal.otto.desktop.layout.DeskLayout
import io.thernal.otto.desktop.layout.PrefsLayoutStore
import io.thernal.otto.desktop.remote.RemoteDesk
import io.thernal.otto.desktop.remote.RemoteStatus
import io.thernal.otto.desktop.settings.DeskPreferences
import io.thernal.otto.desktop.settings.PrefsSettingsStore
import io.thernal.otto.desktop.settings.ThemeChoice
import java.awt.Desktop
import java.awt.Dimension
import java.awt.SystemTray
import java.awt.desktop.AppReopenedListener
import java.io.File
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

/**
 * Otto on a computer: Otto's chat in a window and the menu-bar or tray icon with the needs-you count. On macOS the
 * menus are the screen's menu bar and a Dock icon reopens the window; elsewhere the tray holds the menus. Closing the
 * window keeps Otto running where there is an icon to open it again, and quits where the desktop has no tray.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    // The terminals are Swing's: blending lets the window's own tree draw over them — overlay-kit's menus, dialogs and
    // tooltips, and the toast — so nothing opens a window of its own.
    System.setProperty("compose.interop.blending", "true")
    val crashes = CrashLog().also(CrashLog::watchThreads)
    application {
        CompositionLocalProvider(LocalWindowExceptionHandlerFactory provides crashes.windows()) { Otto() }
    }
}

@Composable
private fun ApplicationScope.Otto() {
    var isOpen by remember { mutableStateOf(true) }
    var page by remember { mutableStateOf<DeskPage>(DeskPage.Chat) }
    val scope = rememberCoroutineScope()
    val layout = remember { DeskLayout(PrefsLayoutStore(), scope) }
    val ui = remember { DeskUi() }
    val preferences = remember { DeskPreferences(PrefsSettingsStore()) }
    val devices = remember { DeviceModel() }
    val model = remember { OttoModel(scope).also(OttoModel::start) }
    val remote = remember { RemoteDesk.open(File(System.getProperty("user.home"), ".config/otto")) }
    val isMac = HostOs.current == HostOs.MacOs
    val hasTray = remember { isMac || SystemTray.isSupported() }
    val board = remember { BoardModel(scope, remote = remote).also(BoardModel::start) }
    val remoteStatus by (remote?.status ?: remember { kotlinx.coroutines.flow.MutableStateFlow<RemoteStatus>(RemoteStatus.Off("not set up")) }).collectAsState()
    val chat by model.state.collectAsState()
    val boardState by board.state.collectAsState()
    val now by produceState(Clock.System.now()) {
        while (true) {
            delay(TICK)
            value = Clock.System.now()
        }
    }
    val timeZone = TimeZone.currentSystemDefault()
    val board0 = remember(boardState, now) { boardState.toDesk(now, timeZone) }
    val settings = preferences.settings
    val isDark = when (settings.theme) {
        ThemeChoice.System -> isSystemInDarkTheme()
        ThemeChoice.Light -> false
        ThemeChoice.Dark -> true
    }
    // The first open waits for the daemon's own name; a computer with no daemon has nothing to name.
    var welcome by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        while (!preferences.settings.isWelcomed && welcome == null) {
            welcome = devices.thisName()
            if (welcome == null) {
                delay(WELCOME_RETRY)
            }
        }
    }
    val agentChat = remember { AgentChatModel(command = board::command, answer = board::answer, sendFiles = board::sendFiles) }
    val openChat by agentChat.state.collectAsState()
    val openAgent = (page as? DeskPage.Agent)?.let { board0.agents.agent(it.ref) }
    // The open agent's transcript is read when it opens, and again a moment after each change of it.
    LaunchedEffect(openAgent?.ref, openAgent?.updatedAt) {
        val agent = openAgent ?: return@LaunchedEffect
        if (openChat.ref == agent.ref) {
            delay(CHAT_SETTLE)
        }
        agentChat.load(agent)
    }
    val archive = remember { ArchiveModel(command = board::command) }
    val archiveState by archive.state.collectAsState()
    LaunchedEffect(board0.agents.closed, board0.agents.computers) {
        archive.update(board0.agents.closed, board0.agents.computers)
    }
    // A search runs once the typing rests; the next change of the words cancels it.
    LaunchedEffect(archiveState.query.trim(), archiveState.attempt) { archive.search() }
    val newAgent = remember { NewAgentModel(preferences = preferences, command = board::command) }
    val newChat by newAgent.state.collectAsState()
    val newPage = page as? DeskPage.NewAgent
    val computers = board0.agents.computers
    // The new agent's chat reads its computer's repos as it opens, and again when a computer comes or goes.
    LaunchedEffect(newPage, computers.map { it.id to it.isOnline }) {
        if (newPage != null) {
            newAgent.show(newPage, computers)
        } else if (newAgent.state.value.isCloning) {
            newAgent.reset()
        }
    }
    LaunchedEffect(computers) { newAgent.update(computers) }
    // A started agent's chat takes the page once the board lists it; a start passed on leads back to Otto's.
    val started = newChat.opened?.takeIf { board0.agents.agent(it) != null }
    LaunchedEffect(newChat.opened, started, newChat.isSent, newPage) {
        val isOpened = newChat.opened != null
        if (newPage == null) {
            if (isOpened || newChat.isSent) {
                newAgent.reset()
            }
        } else if (newChat.page == newPage && (started != null || newChat.isSent)) {
            page = started?.let { DeskPage.Agent(it) } ?: DeskPage.Chat
            ui.cursor = null
            newAgent.reset()
        }
    }
    val desk = board0.copy(
        agents = board0.agents.named(layout.folderNames).marked(layout.finishedSeen),
        newAgent = newChat,
        archive = archiveState,
        chat = openChat,
        settings = settings,
        isSending = chat.sending,
        isStopping = chat.acting == "interrupt",
        isRenewing = chat.acting == "renew",
        notice = chat.notice,
    )
    val messages = remember(chat.rows, desk.waiting) { chat.rows.toMessages(desk.waiting, timeZone) }
    val actions = DeskActions(
        onSend = { text, taskId, replyTo -> model.send(text, taskId, replyTo = replyTo) },
        onSendFiles = { text, taskId, files, replyTo -> model.send(text, taskId, files, replyTo) },
        onStop = { model.act("interrupt") },
        onRenew = { model.act("renew") },
        onDismissNotice = model::dismissNotice,
        onPage = { page = it },
        onAgree = { topic, on ->
            when (val result = board.command("agreementSet", mapOf("topic" to topic, "on" to on))) {
                is CommandResult.Done -> Outcome.Done
                is CommandResult.Failed -> Outcome.Failed(result.reason)
            }
        },
        agent = DeskAgentActions(
            onSend = agentChat::send,
            onChoose = agentChat::choose,
            onEscape = agentChat::escape,
            onStop = agentChat::stop,
            onClear = agentChat::clear,
            onClose = agentChat::close,
            onGitStatus = agentChat::gitStatus,
            onEarlier = agentChat::loadEarlier,
            onDismissNotice = agentChat::dismissNotice,
        ),
        archive = DeskArchiveActions(
            onQuery = archive::query,
            onRetry = archive::retry,
            onOpen = { closed -> scope.launch { archive.open(closed) }.join() },
            onEarlier = { scope.launch { archive.loadEarlier() }.join() },
        ),
        newAgent = DeskNewAgentActions(
            onDraft = newAgent::draft,
            onBranch = newAgent::branch,
            onOpen = newAgent::open,
            onChoose = { index -> scope.launch { newAgent.choose(index) } },
            onDismissPicker = newAgent::dismissPicker,
            onRetry = newAgent::retry,
            // Leaving the page does not stop a start on its way.
            onStart = { scope.launch { newAgent.start() }.join() },
            onDismissNotice = newAgent::dismissNotice,
        ),
        settings = DeskSettingsActions(
            onTheme = { choice -> preferences.update { copy(theme = choice) } },
            onAccent = { hue -> preferences.update { copy(accentHue = hue) } },
            onMicrophone = { name -> preferences.update { copy(microphone = name) } },
            onSpeaker = { name -> preferences.update { copy(speaker = name) } },
            onLanguage = { tag -> preferences.update { copy(language = tag) } },
            onVoice = { name -> preferences.update { copy(voice = name) } },
            onRename = devices::rename,
            onRemove = devices::remove,
            onPair = devices::pair,
        ),
    )
    var ownWindow: ComposeWindow? by remember { mutableStateOf(null) }
    // Every way out writes the layout first: a change in the last moment before quitting is not lost.
    val quit = {
        layout.flush()
        exitApplication()
    }
    // With no tray (a Linux desktop without one) a closed window could not be opened again.
    val close = { if (hasTray) isOpen = false else quit() }
    val entries = deskEntries(
        DeskContext(
            desk = desk,
            page = page,
            actions = actions,
            layout = layout,
            ui = ui,
            scope = scope,
            host = DeskHost(
                onCloseWindow = close,
                onMinimise = { ownWindow?.isMinimized = true },
                onQuit = quit,
            ),
        ),
    )
    val homeKeys = remember { HomeKeys() }
    val windowEntries = entries.mapNotNull { entry ->
        when (entry.id) {
            // ⌘W closes a tab in the home, so the window takes Shift with it.
            "close-window" -> entry.on(HomeChords.CloseWindow)
            "minimise", "go-settings" -> entry
            else -> null
        }
    }
    val shownEntries = if (page == DeskPage.Settings) entries else homeKeys.entries
    LaunchedEffect(Unit) {
        val desktop = if (Desktop.isDesktopSupported()) Desktop.getDesktop() else null
        if (desktop?.isSupported(Desktop.Action.APP_EVENT_REOPENED) == true) {
            desktop.addAppEventListener(AppReopenedListener { isOpen = true })
        }
        // The system's application menu: About shows the version in Settings, ⌘, opens Settings, ⌘Q quits as the tray does.
        if (desktop?.isSupported(Desktop.Action.APP_ABOUT) == true) {
            desktop.setAboutHandler {
                isOpen = true
                page = DeskPage.Settings
            }
        }
        if (desktop?.isSupported(Desktop.Action.APP_PREFERENCES) == true) {
            desktop.setPreferencesHandler {
                isOpen = true
                page = DeskPage.Settings
            }
        }
        if (desktop?.isSupported(Desktop.Action.APP_QUIT_HANDLER) == true) {
            // The quit goes ahead (logging out and shutting down wait for every app's answer).
            desktop.setQuitHandler { _, response ->
                layout.flush()
                response.performQuit()
            }
        }
    }
    if (hasTray) {
        Tray(
            icon = trayIcon(desk.needsCount),
            tooltip = if (desk.needsCount > 0) "Otto — ${desk.needsCount} need you" else "Otto",
            onAction = { isOpen = true },
            menu = {
                Item("Open Otto", onClick = { isOpen = true })
                if (desk.needsCount > 0) {
                    Item(
                        "${desk.needsCount} need you",
                        onClick = {
                            isOpen = true
                            page = DeskPage.Chat
                        },
                    )
                } else {
                    Item("Nothing needs you", enabled = false, onClick = {})
                }
                entries.firstOrNull { it.id == "stop" }?.let { stop ->
                    Item(stop.label, enabled = stop.isEnabled, onClick = stop.run)
                }
                Separator()
                if (!isMac) {
                    TrayEntries(shownEntries)
                }
                Item("Quit Otto", onClick = quit)
            },
        )
    }
    if (isOpen) {
        val saved = remember { layout.frame }
        val frame = remember { saved?.takeIf { it.fits(connectedScreens()) } }
        val windowState = rememberWindowState(
            position = when {
                frame != null -> WindowPosition(frame.x.dp, frame.y.dp)
                saved != null -> WindowPosition(Alignment.Center)
                else -> WindowPosition.PlatformDefault
            },
            size = frame?.let { DpSize(it.width.dp, it.height.dp) } ?: DpSize(1280.dp, WINDOW_HEIGHT),
            placement = if (frame?.isMaximised == true) WindowPlacement.Maximized else WindowPlacement.Floating,
        )
        Window(
            onCloseRequest = close,
            title = "Otto",
            state = windowState,
            onPreviewKeyEvent = { event ->
                // The home hears its keys itself, before a terminal does.
                val pressed = if (isMac || page != DeskPage.Settings) null else deskShortcut(event, entries)
                pressed?.run?.invoke()
                pressed != null
            },
        ) {
            window.minimumSize = Dimension(MIN_WIDTH, MIN_HEIGHT)
            DisposableEffect(window) {
                ownWindow = window
                onDispose { ownWindow = null }
            }
            if (isMac) {
                DeskMenuBar(shownEntries)
            }
            RememberFrame(windowState, layout)
            // An agent's finished turn is looked at once its chat is open in the window the owner is in.
            val looked = openAgent?.takeIf { LocalWindowInfo.current.isWindowFocused }
            LaunchedEffect(looked?.ref, looked?.finishedAt) {
                val at = looked?.finishedAt ?: return@LaunchedEffect
                layout.seeFinished(looked.ref.key, at, board0.agents.all.map { it.ref.key }.toSet())
            }
            val isGated = remote != null && !boardState.isDaemonHere && boardState.source != BoardSource.Local
            Box {
                OtThemeProvider(isDark = isDark, device = OtDevice.Desk) {
                    DeskOverlays(isCovered = isGated || welcome != null) {
                        // Settings and pairing are the window of before, in the new look, until the design draws them.
                        if (page == DeskPage.Settings) {
                            DeskWindow(
                                desk = desk,
                                page = page,
                                messages = messages,
                                problem = null,
                                actions = actions,
                                isDark = isDark,
                                accentHue = settings.accentHue,
                                layout = layout,
                                ui = ui,
                                entries = entries,
                            )
                        } else {
                            HomeWindow(
                                boardState = boardState,
                                command = board::command,
                                keys = homeKeys,
                                windowEntries = windowEntries,
                                tabs = remember(window) {
                                    WindowTabs(orders = board.windowOrders(), onDone = board::tabDone, toFront = {
                                        windowState.isMinimized = false
                                        window.toFront()
                                        val desktop = Desktop.getDesktop().takeIf { Desktop.isDesktopSupported() }
                                        if (desktop?.isSupported(Desktop.Action.APP_REQUEST_FOREGROUND) == true) desktop.requestForeground(true)
                                    })
                                },
                            )
                        }
                    }
                }
                if (isGated) {
                    DeskRemoteGate(
                        status = remoteStatus,
                        onSignIn = { scope.launch { remote.signIn() } },
                        isDark = isDark,
                        accentHue = settings.accentHue,
                    )
                }
                val name = welcome
                if (name != null) {
                    DeskWelcome(
                        defaultName = name,
                        onRename = devices::renameThis,
                        pair = devices::pair,
                        onNamed = { preferences.update { copy(isWelcomed = true) } },
                        onDone = { welcome = null },
                        isDark = isDark,
                        accentHue = settings.accentHue,
                    )
                }
            }
        }
    }
}

private val TICK = 15.seconds
private val CHAT_SETTLE = 800.milliseconds
private val WELCOME_RETRY = 3.seconds

/** The window includes the 28 dp title bar: its content is 1280 × 800. */
private val WINDOW_HEIGHT = 828.dp
private const val MIN_WIDTH = 480
private const val MIN_HEIGHT = 560
