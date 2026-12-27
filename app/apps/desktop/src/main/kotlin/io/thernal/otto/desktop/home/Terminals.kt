package io.thernal.otto.desktop.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import com.jediterm.core.util.TermSize
import com.jediterm.terminal.ProcessTtyConnector
import com.jediterm.terminal.TerminalColor
import com.jediterm.terminal.TextStyle
import com.jediterm.terminal.emulator.ColorPalette
import com.jediterm.terminal.model.StyleState
import com.jediterm.terminal.model.TerminalTextBuffer
import com.jediterm.terminal.ui.JediTermWidget
import com.jediterm.terminal.ui.TerminalPanel
import com.jediterm.terminal.ui.TerminalWidget
import com.jediterm.terminal.ui.TerminalWidgetListener
import com.jediterm.terminal.ui.settings.DefaultSettingsProvider
import com.jediterm.terminal.ui.settings.SettingsProvider
import com.jediterm.terminal.util.CharUtils
import com.pty4j.PtyProcess
import com.pty4j.PtyProcessBuilder
import com.pty4j.WinSize
import io.thernal.otto.core.daemon.OttoInstance
import io.thernal.otto.core.designsystem.foundation.ot.OtColors
import java.awt.Dimension
import java.awt.Font
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import java.io.File
import java.nio.charset.StandardCharsets
import javax.swing.JScrollBar
import javax.swing.SwingUtilities
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * What a terminal of the window runs: an agent's tmux window ([Pane]), Otto's own window ([Otto]), or a shell in a
 * group's folder ([Shell]). Every one is a plain terminal: the program's own screen, nothing laid over it.
 */
sealed interface TermSpec {
    val title: String

    /** An agent's tmux pane, attached as cmux's tab attaches it: its window linked alone into a session of its own. */
    data class Pane(override val title: String, val socket: String, val pane: String) : TermSpec

    /** Otto's own window: `otto chat`. */
    data object Otto : TermSpec {
        override val title = OttoInstance.current.title
    }

    /** A login shell in [folder]; running [command] first when there is one, the shell staying after it. */
    data class Shell(override val title: String, val folder: String, val command: String? = null) : TermSpec
}

/** The design's terminal: its sixteen colours on the page's ground, the body's grey, JetBrains Mono at [textSize]. */
private class OttoSettings(
    private val colors: OtColors,
    private val font: Font,
    var textSize: Float,
) : DefaultSettingsProvider() {
    private fun Color.jedi() = com.jediterm.core.Color(toArgb() and 0xFFFFFF)

    private val palette = object : ColorPalette() {
        override fun getForegroundByColorIndex(index: Int) = colors.ansi[index.coerceIn(0, 15)].jedi()

        override fun getBackgroundByColorIndex(index: Int) =
            if (index == 0) colors.background02.jedi() else colors.ansi[index.coerceIn(0, 15)].jedi()
    }

    override fun getTerminalColorPalette(): ColorPalette = palette

    override fun getTerminalFont(): Font = font.deriveFont(textSize)

    override fun getTerminalFontSize(): Float = textSize

    override fun getLineSpacing(): Float = 1.25f

    override fun getDefaultForeground(): TerminalColor = TerminalColor(colors.content02.jedi())

    override fun getDefaultBackground(): TerminalColor = TerminalColor(colors.background02.jedi())

    override fun getSelectionColor(): TextStyle = TextStyle(
        TerminalColor(colors.content01.jedi()),
        TerminalColor(colors.tint(colors.interactive01, 45).compositeOver(colors.background02).jedi()),
    )

    override fun useAntialiasing(): Boolean = true

    override fun audibleBell(): Boolean = false

    override fun caretBlinkingMs(): Int = 600

    override fun copyOnSelect(): Boolean = false

    override fun scrollToBottomOnTyping(): Boolean = true
}

/**
 * A pty's process as JediTerm reads it, resized with the panel. With [clipboard], what it asks to copy is taken out of
 * what it prints.
 */
private class PtyConnector(
    private val process: PtyProcess,
    private val name: String,
    private val clipboard: ClipboardSequences?,
) : ProcessTtyConnector(process, StandardCharsets.UTF_8) {
    /** Read and passed, not yet given to JediTerm. */
    private val passed = StringBuilder()

    override fun getName(): String = name

    override fun read(buf: CharArray, offset: Int, length: Int): Int {
        if (clipboard == null) return super.read(buf, offset, length)
        while (passed.isEmpty()) {
            val count = super.read(buf, offset, length)
            if (count < 0) return count
            passed.append(clipboard.pass(String(buf, offset, count)))
        }
        val count = minOf(length, passed.length)
        passed.toCharArray(buf, offset, 0, count)
        passed.delete(0, count)
        return count
    }

    override fun ready(): Boolean = passed.isNotEmpty() || super.ready()

    override fun resize(termSize: TermSize) {
        if (process.isAlive) process.winSize = WinSize(termSize.columns, termSize.rows)
    }
}

/** A terminal's screen: its [rows] from the top, each [cellWidth] by [cellHeight] a character, the first [inset] from the left. */
data class TermLook(
    val rows: List<String>,
    val cellWidth: Int,
    val cellHeight: Int,
    val inset: Int,
)

/** What is told of a terminal: its screen may have changed ([onScreen], on any thread), the row the mouse is over, a press. */
class TermHooks {
    @Volatile
    var onScreen: () -> Unit = {}
    var onHover: (Int?) -> Unit = {}
    var onPress: () -> Unit = {}

    fun clear() {
        onScreen = {}
        onHover = {}
        onPress = {}
    }
}

/** A terminal that runs: its widget, its process; [onEnd] when the process ends. */
class TermSession internal constructor(val spec: TermSpec, val widget: JediTermWidget, private val process: PtyProcess) {
    val isAlive: Boolean get() = process.isAlive

    /** Where something lies over its panel ([CoveredSwing]). */
    val openings = SwingOpenings()

    private val panel get() = widget.terminalPanel as? OttoTermPanel

    /** What its screen shows now, and the size it is drawn in. */
    fun look(): TermLook? = panel?.look()

    /** Who is told of its screen and the mouse over it; `null` on a widget that is not Otto's. */
    val hooks: TermHooks? get() = panel?.hooks

    fun close() {
        runCatching { widget.close() }
        runCatching { process.destroy() }
    }

    fun focus() = SwingUtilities.invokeLater { widget.terminalPanel.requestFocusInWindow() }

    internal fun resizeText(size: Float) = (widget as? OttoTermWidget)?.resizeText(size)

    /** Types [text] into it, as if from the keyboard. */
    fun type(text: String) = runCatching { widget.ttyConnector?.write(text) }
}

/**
 * The window's terminals, kept while their tab is away so a tab comes back as it was: by key, started on first sight,
 * ended with [close] or when their program ends ([onEnd]).
 */
class TermHost(private val colors: () -> OtColors, private val onEnd: (String) -> Unit, private val canStart: Boolean = true) {
    private val sessions = mutableMapOf<String, TermSession>()

    /** The size of every terminal's text, those started later too. */
    var textSize: Float = HomeState.TEXT_SIZE
        set(size) {
            if (size == field) return
            field = size
            sessions.values.forEach { it.resizeText(size) }
        }

    fun session(key: String, spec: TermSpec): TermSession? {
        if (!canStart) return null
        sessions[key]?.takeIf { it.isAlive && it.spec == spec }?.let { return it }
        sessions.remove(key)?.close()
        return runCatching { start(key, spec) }.onFailure { CrashNote.note("terminal $key", it) }.getOrNull()?.also { sessions[key] = it }
    }

    fun close(key: String) {
        sessions.remove(key)?.close()
    }

    /** Ends every terminal whose key is not in [keep]. */
    fun retain(keep: Set<String>) {
        (sessions.keys - keep).forEach(::close)
    }

    fun closeAll() {
        sessions.values.forEach(TermSession::close)
        sessions.clear()
    }

    private fun start(key: String, spec: TermSpec): TermSession {
        val home = System.getProperty("user.home")
        val (command, folder) = when (spec) {
            is TermSpec.Pane -> listOf(ottoProgram(), "dashboard", "attach", "--socket", spec.socket, "--pane", spec.pane) to home
            TermSpec.Otto -> listOf(ottoProgram(), "chat") to home
            is TermSpec.Shell -> {
                val shell = System.getenv("SHELL") ?: "/bin/zsh"
                val folder = spec.folder.expandHome().takeIf { File(it).isDirectory } ?: home
                (if (spec.command == null) listOf(shell, "-l") else listOf(shell, "-lc", "${spec.command}; exec $shell -l")) to folder
            }
        }
        val process = PtyProcessBuilder(command.toTypedArray())
            .setEnvironment(terminalEnvironment())
            .setDirectory(folder)
            .setInitialColumns(120)
            .setInitialRows(40)
            .start()
        val widget = OttoTermWidget(OttoSettings(colors = colors(), font = terminalFont(), textSize = textSize))
        widget.ttyConnector = PtyConnector(
            process = process,
            name = spec.title,
            // In a tmux window only tmux itself asks for the clipboard (its `set-clipboard external`); in a plain shell
            // any program, or a file shown there, could.
            clipboard = if (spec is TermSpec.Shell) null else ClipboardSequences(::copyToClipboard),
        )
        widget.addListener(object : TerminalWidgetListener {
            override fun allSessionsClosed(widget: TerminalWidget) {
                SwingUtilities.invokeLater {
                    if (sessions[key]?.widget === widget) sessions.remove(key)
                    onEnd(key)
                }
            }
        })
        widget.start()
        return TermSession(spec, widget, process)
    }
}

/**
 * JediTerm's widget without its scrollbar: the wheel and the keys still scroll (the terminal's own model), only the
 * bar that drew a white strip at the terminal's right is gone.
 */
private class OttoTermWidget(private val settings: OttoSettings) : JediTermWidget(TERM_COLUMNS, TERM_ROWS, settings) {
    fun resizeText(size: Float) {
        settings.textSize = size
        (terminalPanel as OttoTermPanel).refont()
    }

    override fun createScrollBar(): JScrollBar = JScrollBar().apply {
        isVisible = false
        preferredSize = Dimension(0, 0)
    }

    override fun createTerminalPanel(settings: SettingsProvider, style: StyleState, buffer: TerminalTextBuffer): TerminalPanel =
        OttoTermPanel(settings, buffer, style)
}

/** JediTerm's panel, its text under a trackpad's fingers going as far as they do ([TrackpadLines]). */
private class OttoTermPanel(settings: SettingsProvider, buffer: TerminalTextBuffer, style: StyleState) :
    TerminalPanel(settings, buffer, style) {
    private val trackpad = TrackpadLines()
    val hooks = TermHooks()

    init {
        buffer.addModelListener { hooks.onScreen() }
        verticalScrollModel.addChangeListener { hooks.onScreen() }
    }

    fun look(): TermLook {
        val buffer = terminalTextBuffer
        buffer.lock()
        val rows = try {
            (0 until buffer.height).map { row -> buffer.getLine(row + myClientScrollOrigin).text }
        } finally {
            buffer.unlock()
        }
        return TermLook(rows = rows, cellWidth = myCharSize.width, cellHeight = myCharSize.height, inset = insetX)
    }

    override fun processMouseMotionEvent(event: MouseEvent) {
        val isOver = event.id == MouseEvent.MOUSE_MOVED && myCharSize.height > 0
        hooks.onHover(if (isOver) event.y / myCharSize.height else null)
        super.processMouseMotionEvent(event)
    }

    override fun processMouseEvent(event: MouseEvent) {
        if (event.id == MouseEvent.MOUSE_EXITED) hooks.onHover(null)
        if (event.id == MouseEvent.MOUSE_PRESSED) hooks.onPress()
        super.processMouseEvent(event)
    }

    /** Takes the settings' font again: the program gets the columns and rows that now fit. */
    fun refont() {
        reinitFontAndResize()
        repaint()
    }

    override fun getFontToDisplay(text: CharArray, start: Int, end: Int, style: TextStyle): Font =
        super.getFontToDisplay(text, start, end, style).orSystemsFor(text, start, end)

    override fun processMouseWheelEvent(event: MouseWheelEvent) {
        val lines = if (event.isShiftDown) null else trackpad.lines(event.preciseWheelRotation, event.wheelRotation, event.`when`, myCharSize.height)
        if (lines == null) {
            super.processMouseWheelEvent(event)
            return
        }
        // One each: a program in the terminal is told of one turn for an event, however far it went.
        repeat(abs(lines)) { super.processMouseWheelEvent(event.oneLine(lines.sign)) }
        event.consume()
    }

    private fun MouseWheelEvent.oneLine(way: Int) = MouseWheelEvent(
        component, id, `when`, modifiersEx, x, y, xOnScreen, yOnScreen, clickCount, isPopupTrigger,
        MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, way, way.toDouble(),
    )
}

/**
 * [session]'s terminal, filling what it is given; focused when it comes into sight if [isFocused]. A Swing panel calls
 * its factory once, so the panel is keyed by the session: another group's or tab's terminal gets a panel of its own,
 * never the widget the last one showed.
 */
@Composable
fun TerminalView(session: TermSession, modifier: Modifier = Modifier, isFocused: Boolean = true) {
    key(session) {
        CoveredSwing(factory = { session.widget }, modifier = modifier, openings = session.openings)
    }
    LaunchedEffect(session, isFocused) {
        if (isFocused) {
            delay(60)
            session.focus()
        }
    }
}

private fun copyToClipboard(text: String) = SwingUtilities.invokeLater {
    runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null) }
        .onFailure { CrashNote.note("the selection was not copied", it) }
}

/** The environment of a terminal: the app's, without cmux's and tmux's marks (they would mislead `otto`), in colour. */
private fun terminalEnvironment(): Map<String, String> {
    val env = System.getenv().filterKeys { key -> key != "TMUX" && key != "TMUX_PANE" && !key.startsWith("CMUX_") }.toMutableMap()
    env["TERM"] = "xterm-256color"
    env["COLORTERM"] = "truecolor"
    env.putIfAbsent("LANG", "en_US.UTF-8")
    OttoInstance.current.id?.let { env[OttoInstance.VARIABLE] = it }
    val home = System.getProperty("user.home")
    val extra = listOf("$home/.cargo/bin", "/opt/homebrew/bin", "/usr/local/bin")
    val path = env["PATH"].orEmpty().split(File.pathSeparator).filter { it.isNotBlank() }
    env["PATH"] = (path + extra.filter { it !in path }).joinToString(File.pathSeparator)
    return env
}

/** `otto`: on the PATH, else where `cargo install` and Homebrew put it. */
fun ottoProgram(): String {
    val home = System.getProperty("user.home")
    val path = System.getenv("PATH").orEmpty().split(File.pathSeparator)
    return (path + listOf("$home/.cargo/bin", "/opt/homebrew/bin", "/usr/local/bin"))
        .map { File(it, "otto") }
        .firstOrNull { it.canExecute() }?.path ?: "otto"
}

private var cachedFont: Font? = null

/**
 * This font, or the system's monospace for a sign this one has not: Claude Code's ⏺, ✻ and ⎿ are not in JetBrains Mono,
 * and Java looks no further than a font read from a file.
 */
internal fun Font.orSystemsFor(text: CharArray, start: Int, end: Int): Font {
    val isWhole = (start until end).all { at -> text[at] < FIRST_BEYOND_ASCII || text[at] == CharUtils.DWC } ||
        canDisplayUpTo(text, start, end).let { at -> at == -1 || text[at] == CharUtils.DWC }
    return if (isWhole) this else Font(Font.MONOSPACED, style, size).deriveFont(size2D)
}

private const val FIRST_BEYOND_ASCII = '\u0080'

/** JetBrains Mono from the design system's resources; the system's monospace if it cannot be read. */
internal fun terminalFont(): Font = cachedFont ?: run {
    val loader = TermHost::class.java.classLoader
    val found = listOf(
        "composeResources/otto.core.designsystem.foundation.generated.resources/font/jetbrains_mono.ttf",
        "composeResources/otto.core.designsystem.foundation/font/jetbrains_mono.ttf",
    ).firstNotNullOfOrNull { path -> loader.getResourceAsStream(path) }
    (found?.use { stream -> runCatching { Font.createFont(Font.TRUETYPE_FONT, stream).deriveFont(12.5f) }.getOrNull() } ?: Font(Font.MONOSPACED, Font.PLAIN, 13))
        .also { cachedFont = it }
}

/** `~/x` as a path. */
fun String.expandHome(): String = if (startsWith("~")) System.getProperty("user.home") + drop(1) else this

/**
 * Where each agent runs in tmux, from the daemon's `sessions.json` on this computer: `{socket, id}` by session. Read
 * again when the file changes. (The daemon's socket does not say it yet.)
 */
object PaneBook {
    private val file = File(System.getProperty("user.home"), "${OttoInstance.current.configFolder}/sessions.json")
    private var readAt = 0L
    private var panes: Map<String, Pair<String, String>> = emptyMap()

    @Synchronized
    fun paneOf(sessionId: String): Pair<String, String>? {
        val modified = file.lastModified()
        if (modified != readAt) {
            readAt = modified
            panes = runCatching {
                Json.parseToJsonElement(file.readText()).jsonObject.mapNotNull { (id, session) ->
                    val pane = (session as? JsonObject)?.get("pane") as? JsonObject ?: return@mapNotNull null
                    val inner = pane["pane"] as? JsonObject ?: return@mapNotNull null
                    val socket = inner["socket"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val paneId = inner["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    id to (socket to paneId)
                }.toMap()
            }.getOrDefault(panes)
        }
        return panes[sessionId]
    }
}

/** A note in the crash log for what failed without stopping the app. */
internal object CrashNote {
    fun note(what: String, error: Throwable) {
        System.err.println("otto desktop: $what: ${error.message}")
    }
}

private const val TERM_COLUMNS = 120
private const val TERM_ROWS = 40
