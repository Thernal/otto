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
import io.thernal.otto.core.daemon.HostOs
import io.thernal.otto.core.daemon.OttoInstance
import io.thernal.otto.core.designsystem.foundation.ot.OtDevice
import io.thernal.otto.core.designsystem.foundation.ot.OtThemeProvider
import io.thernal.otto.desktop.board.BoardModel
import io.thernal.otto.desktop.board.BoardSource
import io.thernal.otto.desktop.desk.needsCount
import io.thernal.otto.desktop.desk.DeskMenuBar
import io.thernal.otto.desktop.desk.DeskRemoteGate
import io.thernal.otto.desktop.desk.DeskWelcome
import io.thernal.otto.desktop.desk.toDeskDevices
import io.thernal.otto.desktop.home.DeskOverlays
import io.thernal.otto.desktop.home.HomeKeys
import io.thernal.otto.desktop.home.HomePage
import io.thernal.otto.desktop.home.HomeState
import io.thernal.otto.desktop.home.HomeWindow
import io.thernal.otto.desktop.home.SettingsActions
import io.thernal.otto.desktop.home.SettingsPage
import io.thernal.otto.desktop.home.WindowTabs
import io.thernal.otto.desktop.home.windowEntries
import io.thernal.otto.desktop.layout.DeskLayout
import io.thernal.otto.desktop.remote.RemoteDesk
import io.thernal.otto.desktop.remote.RemoteStatus
import io.thernal.otto.desktop.settings.DeskPreferences
import io.thernal.otto.desktop.settings.PrefsSettingsStore
import io.thernal.otto.desktop.settings.ThemeChoice
import io.thernal.otto.desktop.swipe.MacTrackpad
import io.thernal.otto.desktop.swipe.PageSwipe
import java.awt.Desktop
import java.awt.Dimension
import java.awt.SystemTray
import java.awt.desktop.AppReopenedListener
import java.io.File
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Otto on a computer: the home in a window and the menu-bar or tray icon with the needs-you count. On macOS the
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
    val scope = rememberCoroutineScope()
    val layout = remember { DeskLayout(scope = scope) }
    val preferences = remember { DeskPreferences(PrefsSettingsStore()) }
    val devices = remember { DeviceModel() }
    val home = remember { HomeState() }
    val remote = remember { RemoteDesk.open(File(System.getProperty("user.home"), OttoInstance.current.configFolder)) }
    val title = OttoInstance.current.title
    val isMac = HostOs.current == HostOs.MacOs
    val hasTray = remember { isMac || SystemTray.isSupported() }
    val board = remember { BoardModel(scope, remote = remote).also(BoardModel::start) }
    val remoteStatus by (remote?.status ?: remember { MutableStateFlow<RemoteStatus>(RemoteStatus.Off("not set up")) }).collectAsState()
    val boardState by board.state.collectAsState()
    val now by produceState(Clock.System.now()) {
        while (true) {
            delay(TICK)
            value = Clock.System.now()
        }
    }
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
    val needsCount = remember(boardState, now) { boardState.board.needsCount(now) }
    var ownWindow: ComposeWindow? by remember { mutableStateOf(null) }
    // Every way out writes the layout first: a change in the last moment before quitting is not lost.
    val quit = {
        layout.flush()
        exitApplication()
    }
    // With no tray (a Linux desktop without one) a closed window could not be opened again.
    val close = { if (hasTray) isOpen = false else quit() }
    val homeKeys = remember { HomeKeys() }
    val windowEntries = windowEntries(
        onSettings = { home.page = HomePage.Settings },
        onMinimise = { ownWindow?.isMinimized = true },
        onClose = close,
    )
    LaunchedEffect(Unit) {
        val desktop = if (Desktop.isDesktopSupported()) Desktop.getDesktop() else null
        if (desktop?.isSupported(Desktop.Action.APP_EVENT_REOPENED) == true) {
            desktop.addAppEventListener(AppReopenedListener { isOpen = true })
        }
        // The system's application menu: About shows the version in Settings, ⌘, opens Settings, ⌘Q quits as the tray does.
        val openSettings = {
            isOpen = true
            home.page = HomePage.Settings
        }
        if (desktop?.isSupported(Desktop.Action.APP_ABOUT) == true) {
            desktop.setAboutHandler { openSettings() }
        }
        if (desktop?.isSupported(Desktop.Action.APP_PREFERENCES) == true) {
            desktop.setPreferencesHandler { openSettings() }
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
            icon = trayIcon(needsCount),
            tooltip = if (needsCount > 0) "$title — $needsCount need you" else title,
            onAction = { isOpen = true },
            menu = {
                Item("Open $title", onClick = { isOpen = true })
                if (needsCount > 0) {
                    Item(
                        "$needsCount need you",
                        onClick = {
                            isOpen = true
                            home.page = HomePage.Otto
                        },
                    )
                } else {
                    Item("Nothing needs you", enabled = false, onClick = {})
                }
                Separator()
                if (!isMac) {
                    TrayEntries(homeKeys.entries)
                }
                Item("Quit $title", onClick = quit)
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
            title = title,
            state = windowState,
        ) {
            window.minimumSize = Dimension(MIN_WIDTH, MIN_HEIGHT)
            DisposableEffect(window) {
                ownWindow = window
                onDispose { ownWindow = null }
            }
            val swipe = remember { if (isMac) PageSwipe(isMotionReduced = MacTrackpad::isMotionReduced, onTick = MacTrackpad::tick) else PageSwipe() }
            if (isMac) {
                DisposableEffect(window, swipe) {
                    val stop = MacTrackpad.listen(handle = window.windowHandle, onStep = swipe::hear)
                    onDispose(stop)
                }
                DeskMenuBar(homeKeys.entries)
            }
            RememberFrame(windowState, layout)
            val isGated = remote != null && !boardState.isDaemonHere && boardState.source != BoardSource.Local
            Box {
                OtThemeProvider(isDark = isDark, device = OtDevice.Desk) {
                    DeskOverlays(isCovered = isGated || welcome != null) {
                        HomeWindow(
                            boardState = boardState,
                            command = board::command,
                            state = home,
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
                            swipe = swipe,
                            settings = {
                                SettingsPage(
                                    state = home,
                                    theme = settings.theme,
                                    devices = remember(boardState, now) { boardState.toDeskDevices(now) },
                                    actions = SettingsActions(
                                        onTheme = { choice -> preferences.update { copy(theme = choice) } },
                                        onRename = devices::rename,
                                        onRemove = devices::remove,
                                        onPair = devices::pair,
                                    ),
                                )
                            },
                        )
                    }
                    if (isGated) {
                        DeskRemoteGate(
                            status = remoteStatus,
                            onSignIn = { scope.launch { remote.signIn() } },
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
                        )
                    }
                }
            }
        }
    }
}

private val TICK = 15.seconds
private val WELCOME_RETRY = 3.seconds

/** The window includes the 28 dp title bar: its content is 1280 × 800. */
private val WINDOW_HEIGHT = 828.dp
private const val MIN_WIDTH = 480
private const val MIN_HEIGHT = 560
