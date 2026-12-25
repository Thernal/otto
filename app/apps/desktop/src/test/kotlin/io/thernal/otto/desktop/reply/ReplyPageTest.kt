package io.thernal.otto.desktop.reply

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import io.thernal.otto.core.designsystem.components.ot.LocalOtTooltip
import io.thernal.otto.core.designsystem.foundation.ot.OtDevice
import io.thernal.otto.core.designsystem.foundation.ot.OtThemeProvider
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat

/** The reply's page under a pointer and keys; its pictures go to OTTO_SHOTS when that is set. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class ReplyPageTest {
    private val folder = System.getenv("OTTO_SHOTS")?.takeIf { it.isNotBlank() }?.let(::File)
    private val reply = Reply(id = "r", lines = replyLines(listOf("Reading the two places.", TEXT)))
    private val sentAlone = mutableListOf<Int>()
    private var sentAll = 0
    private var now = 0L
    private var isDark = true
    private val scene by lazy {
        ImageComposeScene(width = 1200, height = 760, density = Density(1f), coroutineContext = Dispatchers.Unconfined) {
            OtThemeProvider(isDark = isDark, device = OtDevice.Desk) {
                CompositionLocalProvider(LocalOtTooltip provides { _, content -> content() }) {
                    ReplyPage(reply, problem = null, growth = 1f, actions = ReplyActions({ sentAlone += it }, { sentAll++ }), modifier = Modifier.fillMaxSize())
                }
            }
        }
    }

    @AfterTest
    fun close() = scene.close()

    @Test
    fun `a line pressed is written on, Enter keeps it and the prompt sends it`() {
        draw()
        // The first line: 14 above it, a line 20 high.
        press(x = 200f, y = 24f)
        assertEquals(1, reply.writing)
        reply.type(1, "Which two?")
        draw()
        picture("reply-write")
        key(Key.Enter)
        assertNull(reply.writing)
        assertEquals(listOf(1), reply.drafts)
        // The keyboard is the page's: the arrow goes to the next line, Enter writes there.
        key(Key.DirectionDown)
        key(Key.Enter)
        assertEquals(2, reply.writing)
        reply.type(2, "Good.")
        draw()
        key(Key.Enter, isCommand = true)
        assertEquals(listOf(2), sentAlone)
        reply.leave()
        reply.words = "Good plan. Change these first."
        draw()
        picture("reply-many")
        // The prompt's own line, above its keys.
        press(x = 500f, y = 760f - 42f)
        key(Key.Enter)
        assertEquals(1, sentAll)
        press(x = 1200f - 16f - 40f, y = 760f - 20f)
        assertEquals(2, sentAll)
    }

    @Test
    fun `a light one, with a comment sent`() {
        isDark = false
        reply.type(3, "One release is not enough, half of the phones update a month later. Write both for two.")
        reply.type(5, "Yes.")
        reply.markSent(listOf(5))
        draw()
        picture("reply-light")
        assertEquals(listOf(3), reply.drafts)
    }

    private fun press(x: Float, y: Float) {
        scene.sendPointerEvent(PointerEventType.Move, Offset(x, y))
        scene.sendPointerEvent(PointerEventType.Press, Offset(x, y), button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Release, Offset(x, y), button = PointerButton.Primary)
        draw()
    }

    private fun key(key: Key, isCommand: Boolean = false) {
        scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, isMetaPressed = isCommand))
        scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp, isMetaPressed = isCommand))
        draw()
    }

    private fun draw() = repeat(FRAMES) {
        now += FRAME_NANOS
        scene.render(now)
        Thread.sleep(FRAME_MS)
    }

    private fun picture(name: String) {
        val out = folder ?: return
        out.mkdirs()
        scene.render(now).encodeToData(EncodedImageFormat.PNG)?.bytes?.let { File(out, "$name.png").writeBytes(it) }
    }

    private companion object {
        const val FRAMES = 12
        const val FRAME_NANOS = 16_000_000L
        const val FRAME_MS = 16L
        val TEXT = """
            ## What I propose

            One table, `card_limits`, with a **row** for each change.
            - a row is never updated, only added
            - who changed it and why are columns, not a log line

            Keep the old columns for one release and write to both, then drop them.

            ```sql
            create table card_limits (
              id        bigserial primary key,
              amount    numeric(12, 2) not null
            );
            ```
            On a copy of production this took four minutes for 2.1 million cards. It runs in batches of 5,000, so no table is locked, and the whole of it can be stopped and started again.
        """.trimIndent()
    }
}
