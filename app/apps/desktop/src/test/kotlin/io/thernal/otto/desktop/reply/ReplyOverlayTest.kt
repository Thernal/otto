package io.thernal.otto.desktop.reply

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.core.designsystem.components.ot.LocalOtTooltip
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.core.designsystem.foundation.ot.OtDark
import io.thernal.otto.core.designsystem.foundation.ot.OtDevice
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.ot.OtThemeProvider
import io.thernal.otto.core.protocol.reply.linesShown
import io.thernal.otto.desktop.home.DeskOverlays
import io.thernal.otto.desktop.home.HomeState
import io.thernal.otto.desktop.home.HomeTerm
import io.thernal.otto.desktop.home.SwingOpenings
import io.thernal.otto.desktop.home.TermHost
import io.thernal.otto.desktop.home.TermKind
import io.thernal.otto.desktop.home.TermLook
import io.thernal.otto.desktop.home.TermSpec
import io.thernal.otto.desktop.home.TerminalView
import java.awt.GraphicsEnvironment
import java.awt.event.InputEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.io.File
import java.util.prefs.Preferences
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat

/** The comments over a terminal: on a drawn screen with its pictures (to OTTO_SHOTS, when set), and over a real one in a window. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class ReplyOverlayTest {
    private var over by mutableStateOf<Int?>(null)

    @Test
    fun `the plus opens a comment under its line, Enter keeps it, and the prompt sends all`() {
        for (isDark in listOf(true, false)) {
            over = null
            val reply = Reply().apply { take(listOf(SaidMessage("a", REPLY))) }
            val alone = mutableListOf<Int>()
            var all = 0
            val openings = SwingOpenings()
            val look = TermLook(rows = SCREEN, cellWidth = 8, cellHeight = ROW, inset = 4)
            val scene = ImageComposeScene(width = 1100, height = 640, density = Density(1f), coroutineContext = Dispatchers.Unconfined) {
                OtThemeProvider(isDark = isDark, device = OtDevice.Desk) {
                    CompositionLocalProvider(LocalOtTooltip provides { _, content -> content() }) {
                        Box(Modifier.fillMaxSize().background(OtTheme.colors.background02)) {
                            Column(Modifier.padding(start = 12.dp, top = 6.dp)) {
                                SCREEN.forEach { BasicText(it, Modifier.height(ROW.dp), style = OtTheme.type.code.copy(color = OtTheme.colors.content02), maxLines = 1) }
                            }
                            ReplyLayer(reply, look, linesShown(SCREEN, reply.lines), over, false, NoteActions({ alone += it }, { all++ }), openings, 8.dp, 6.dp)
                        }
                    }
                }
            }
            val tone = if (isDark) "dark" else "light"
            Drawn(scene).run {
                draw()
                assertTrue(!openings.isAt(10, 4 * ROW + 5), "with no mouse on it, all of the terminal is the terminal's")
                over = 4
                draw()
                assertTrue(openings.isAt(10, 4 * ROW + 5))
                assertTrue(!openings.isAt(200, 4 * ROW + 5), "only the edge is taken")
                picture("over-plus-$tone")
                press(x = 14f, y = 6f + 4 * ROW + 8)
                assertEquals(1, reply.writing)
                reply.type(1, "One release is not enough, half of the phones update a month later. Write both for two.")
                draw()
                picture("over-write-$tone")
                assertTrue(openings.isAt(200, 6 * ROW + 10))
                key(Key.Enter)
                assertNull(reply.writing)
                over = 7
                draw()
                press(x = 14f, y = 6f + 7 * ROW + 8)
                reply.type(4, "Who does this?")
                key(Key.Enter, isCommand = true)
                assertEquals(listOf(4), alone)
                reply.leave()
                reply.type(2, "Yes.")
                reply.markSent(listOf(2))
                over = null
                draw()
                picture("over-many-$tone")
                // The count, in the prompt that ends where the agent's own begins.
                press(x = 60f, y = 6f + 16 * ROW - 20)
                picture("over-list-$tone")
                press(x = 1100f - 40f, y = 6f + 16 * ROW - 20)
                assertEquals(1, all)
                // The mark opens its comment again.
                press(x = 14f, y = 6f + 4 * ROW + 8)
                assertEquals(1, reply.writing)
                key(Key.Escape)
                assertEquals(listOf(1, 4), reply.drafts)
            }
            scene.close()
        }
    }

    /** A real terminal in a real window off the screen; the presses are posted to it, the machine's mouse is not touched. */
    @Test
    fun `over a real terminal the edge is the comments' and every other press the terminal's`() {
        if (GraphicsEnvironment.isHeadless()) return
        val blending = System.getProperty(BLENDING)
        System.setProperty(BLENDING, "true")
        val prefs = Preferences.userRoot().node("io/thernal/otto/test-overlay-${System.nanoTime()}")
        val term = HomeTerm(key = "m/a", title = "Plan", state = OtStateKind.Done, now = "", kind = TermKind.Claude, macId = "m", sessionId = "a")
        val replies = Replies(CoroutineScope(Dispatchers.Main), HomeState(prefs)) { _, _ -> CommandResult.Done("""{"messages":[{"id":"a","text":"First of all.\nSecond of all."}]}""") }
        val host = TermHost(colors = { OtDark }, onEnd = {})
        val session = assertNotNull(host.session("k", TermSpec.Shell("t", "~", "clear; printf 'First of all.\\nSecond of all.\\n'; sleep 30")))
        val pressed = mutableListOf<Int>()
        session.widget.terminalPanel.addMouseListener(
            object : MouseAdapter() {
                override fun mousePressed(event: MouseEvent) {
                    pressed += event.modifiersEx and InputEvent.META_DOWN_MASK
                }
            },
        )
        lateinit var window: ComposeWindow
        SwingUtilities.invokeAndWait {
            window = ComposeWindow().apply {
                isUndecorated = true
                focusableWindowState = false
                setBounds(FAR, FAR, 700, 400)
                setContent {
                    OtThemeProvider(isDark = true, device = OtDevice.Desk) {
                        CompositionLocalProvider(LocalOtTooltip provides { _, anchor -> anchor() }) {
                            DeskOverlays {
                                Box(Modifier.fillMaxSize()) {
                                    TerminalView(session, Modifier.fillMaxSize().padding(start = 8.dp, top = 6.dp), isFocused = false)
                                    ReplyOverlay(session, term, replies, left = 8.dp, top = 6.dp)
                                }
                            }
                        }
                    }
                }
                isVisible = true
            }
        }
        try {
            val until = System.currentTimeMillis() + SHELL_MS
            while (session.look()?.rows.orEmpty().none { it.startsWith("Second") } && System.currentTimeMillis() < until) Thread.sleep(50)
            Thread.sleep(SETTLE_MS)
            val look = assertNotNull(session.look())
            val row = look.rows.indexOfFirst { it.startsWith("Second") }
            val y = 6 + row * look.cellHeight + look.cellHeight / 2
            window.press(x = 200, y = y)
            window.press(x = 200, y = y, held = InputEvent.META_DOWN_MASK)
            assertEquals(listOf(0, InputEvent.META_DOWN_MASK), pressed, "a press and a link's press are the terminal's")
            window.press(x = 14, y = y)
            assertEquals(2, pressed.size, "the plus is not")
            assertEquals(1, replies.of(term)?.writing)
            // The comment is over the rows under its line.
            window.press(x = 200, y = y + look.cellHeight)
            assertEquals(2, pressed.size)
            replies.of(term)?.type(1, "Why?")
            window.press(x = 400, y = 6 + look.cellHeight / 2 + (row - 1) * look.cellHeight)
            assertEquals(3, pressed.size)
            assertEquals(listOf(1), replies.of(term)?.drafts, "a press on the terminal keeps the comment")
        } finally {
            SwingUtilities.invokeAndWait { window.dispose() }
            host.closeAll()
            prefs.removeNode()
            blending?.let { System.setProperty(BLENDING, it) } ?: System.clearProperty(BLENDING)
        }
    }

    private fun ComposeWindow.press(x: Int, y: Int, held: Int = 0) {
        fun post(id: Int, at: Int, mask: Int, button: Int) = SwingUtilities.invokeAndWait {
            dispatchEvent(MouseEvent(this, id, System.currentTimeMillis(), mask, at, y, if (button == 0) 0 else 1, false, button))
        }
        // From the text to the edge, as a hand goes: the plus is there once the mouse is on the line.
        post(MouseEvent.MOUSE_MOVED, 300, held, MouseEvent.NOBUTTON)
        Thread.sleep(SETTLE_MS)
        post(MouseEvent.MOUSE_MOVED, x, held, MouseEvent.NOBUTTON)
        post(MouseEvent.MOUSE_PRESSED, x, held or InputEvent.BUTTON1_DOWN_MASK, MouseEvent.BUTTON1)
        post(MouseEvent.MOUSE_RELEASED, x, held, MouseEvent.BUTTON1)
        Thread.sleep(SETTLE_MS)
    }

    /** A scene drawn frame by frame. */
    private class Drawn(private val scene: ImageComposeScene) {
        private var now = 0L

        fun press(x: Float, y: Float) {
            scene.sendPointerEvent(PointerEventType.Move, Offset(x, y))
            scene.sendPointerEvent(PointerEventType.Press, Offset(x, y), button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, Offset(x, y), button = PointerButton.Primary)
            draw()
        }

        fun key(key: Key, isCommand: Boolean = false) {
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, isMetaPressed = isCommand))
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp, isMetaPressed = isCommand))
            draw()
        }

        fun draw() = repeat(FRAMES) {
            now += FRAME_NANOS
            scene.render(now)
            Thread.sleep(FRAME_MS)
        }

        fun picture(name: String) {
            val out = System.getenv("OTTO_SHOTS")?.takeIf { it.isNotBlank() }?.let(::File) ?: return
            out.mkdirs()
            scene.render(now).encodeToData(EncodedImageFormat.PNG)?.bytes?.let { File(out, "$name.png").writeBytes(it) }
        }
    }

    private companion object {
        const val BLENDING = "compose.interop.blending"
        const val FAR = -4000
        const val ROW = 22
        const val FRAMES = 14
        const val FRAME_NANOS = 16_000_000L
        const val FRAME_MS = 16L
        const val SETTLE_MS = 500L
        const val SHELL_MS = 15_000L
        val REPLY = """
            One table, `card_limits`, with a row for each change.

            Keep the old columns for one release and write to both, then drop them.
            - release 1 writes both and reads the old
            - release 2 reads the new
            - release 3 drops the old columns
        """.trimIndent()
        val RULE = "─".repeat(132)
        val SCREEN = listOf(
            "❯ plan the card limits",
            "",
            "● One table, card_limits, with a row for each change.",
            "",
            "  Keep the old columns for one release and write to both, then drop them.",
            "  - release 1 writes both and reads the old",
            "  - release 2 reads the new",
            "  - release 3 drops the old columns",
            "", "", "", "", "",
            "* Worked for 12s",
            "", "",
            RULE,
            "❯ ",
            RULE,
            "  Opus 5.6 · context 31%",
        )
    }
}
