package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.composables.icons.lucide.FolderOpen
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsThemeProvider
import io.thernal.otto.core.protocol.ChatFileDto
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers

/**
 * A message of the Mac app's chat is one selection (the reply's [SelectionContainer]), and some of what it holds opens
 * a layer of its own: a key's tooltip (a file card's Show in Finder, a code block's Copy) and the file viewer's dialog.
 * A layer is a layout tree apart from the window's: were its words part of the message's selection, Compose would
 * place them against the message — on ⌘C, on a drag across them — and throw "layouts are not part of the same
 * hierarchy", the Mac app's crash of 2026-11-22.
 */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class DeskSelectionLayersTest {
    private var nanos = 0L
    private val thrown = mutableListOf<Throwable>()

    @Test
    fun `words are copied while a key's tooltip shows in the same message`() {
        scene {
            SelectionContainer {
                Column {
                    DsText(text = "The notes are ready; open them in Finder.")
                    DsIconButton(icon = Lucide.FolderOpen, contentDescription = "Show notes.txt in Finder", onClick = {})
                }
            }
        }.use { scene ->
            // Words selected with the mouse: the selection takes the focus, so ⌘C reaches it.
            scene.drag(from = Offset(4f, 8f), to = Offset(200f, 9f))
            // The mouse rests on the key until its tooltip shows.
            scene.sendPointerEvent(PointerEventType.Move, Offset(20f, 40f))
            Thread.sleep(TOOLTIP_WAIT_MS)
            scene.settle(FRAMES)
            scene.copy()
        }
        assertTrue(thrown.isEmpty(), thrown.joinToString { it.stackTraceToString() })
    }

    @Test
    fun `words are selected and copied in a file opened from a message`() {
        val text = File(createTempDirectory("otto-viewer").toFile(), "notes.txt")
        text.writeText("The first line of the notes, long enough to drag across from one end to the other.")
        val file = ChatFileDto("a", "notes.txt", "text/plain", text.length(), path = text.path)
        scene {
            SelectionContainer {
                Column {
                    DsText(text = "The notes are ready.")
                    DeskFileViewer(file = file, source = text, onClose = {}, onReveal = {})
                }
            }
        }.use { scene ->
            // The file is read off the main thread: a few frames until its line shows.
            scene.settle(READ_FRAMES)
            scene.drag(from = VIEWER_LINE_START, to = VIEWER_LINE_END)
            scene.copy()
        }
        assertTrue(thrown.isEmpty(), thrown.joinToString { it.stackTraceToString() })
    }

    /** A window-sized scene whose coroutines' exceptions — a pointer handler's among them — are kept, not printed. */
    private fun scene(content: @Composable () -> Unit): ImageComposeScene {
        val caught = CoroutineExceptionHandler { _, throwable -> thrown += throwable }
        val scene = ImageComposeScene(width = WIDE, height = HIGH, density = Density(1f), coroutineContext = Dispatchers.Unconfined + caught) {
            DsThemeProvider(isDark = false) { content() }
        }
        scene.settle(FRAMES)
        return scene
    }

    private fun ImageComposeScene.drag(from: Offset, to: Offset) {
        sendPointerEvent(PointerEventType.Move, from)
        sendPointerEvent(PointerEventType.Press, from, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
        settle(1)
        for (step in 1..STEPS) {
            sendPointerEvent(PointerEventType.Move, from + (to - from) * (step / STEPS.toFloat()), buttons = PointerButtons(isPrimaryPressed = true))
            settle(1)
        }
        sendPointerEvent(PointerEventType.Release, to, button = PointerButton.Primary)
        settle(FRAMES)
    }

    private fun ImageComposeScene.copy() {
        for (type in listOf(KeyEventType.KeyDown, KeyEventType.KeyUp)) {
            sendKeyEvent(KeyEvent(key = Key.C, type = type, isMetaPressed = true))
        }
        settle(FRAMES)
    }

    private fun ImageComposeScene.settle(frames: Int) {
        repeat(frames) {
            render(nanos)
            nanos += FRAME_NANOS
            Thread.sleep(SETTLE_MS)
        }
    }

    private inline fun ImageComposeScene.use(block: (ImageComposeScene) -> Unit) {
        try {
            block(this)
        } finally {
            close()
        }
    }

    private companion object {
        const val WIDE = 1000
        const val HIGH = 700
        const val READ_FRAMES = 10
        const val STEPS = 8
        const val FRAMES = 3
        const val FRAME_NANOS = 100_000_000L
        const val SETTLE_MS = 30L
        const val TOOLTIP_WAIT_MS = 800L

        // Along the viewer's one line: the dialog is centred, 580 wide here, its line under the head.
        val VIEWER_LINE_START = Offset(230f, 383f)
        val VIEWER_LINE_END = Offset(560f, 384f)
    }
}
