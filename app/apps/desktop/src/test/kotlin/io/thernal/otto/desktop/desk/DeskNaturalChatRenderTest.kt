package io.thernal.otto.desktop.desk

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import io.thernal.otto.core.daemon.ChatRole
import io.thernal.otto.core.protocol.ChatAttachment
import io.thernal.otto.core.protocol.ChatFileDto
import io.thernal.otto.desktop.Row
import io.thernal.otto.desktop.board.Board
import io.thernal.otto.desktop.layout.DeskLayout
import io.thernal.otto.desktop.layout.MemoryLayoutStore
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat

/**
 * The chat as a messenger, rendered offscreen: the typing dots, a
 * dropped picture, the drop hint and the "new messages" key. Writes PNGs to `OTTO_SHOTS` when it is set.
 */
@OptIn(ExperimentalComposeUiApi::class)
class DeskNaturalChatRenderTest {
    private val folder = System.getenv("OTTO_SHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    @Test
    fun `Otto typing in light and dark`() {
        val out = folder ?: return
        val rows = DeskFixtures.chat + Row("q", ChatRole.Owner, "Is the 2.4 build out yet?", "", at("10:05"))
        for (isDark in listOf(false, true)) {
            shoot(out, "otto-typing-${tone(isDark)}", rows, isDark, desk = { it.copy(isOttoTyping = true) })
        }
    }

    @Test
    fun `files handed to the owner are cards, one on disk and one gone from the cache`() {
        val out = folder ?: Files.createTempDirectory("shots").toFile()
        val here = File(Files.createTempDirectory("outgoing").toFile(), "report.md").apply { writeText("# Week\n\nDone.") }
        val rows = DeskFixtures.chat + listOf(
            Row("f1", ChatRole.Assistant, "📎 report.md", "", at("10:06"), file = ChatFileDto("a", "report.md", "text/markdown", 2048, "The week", here.path)),
            Row("f2", ChatRole.Assistant, "📎 old.pdf", "", at("10:07"), file = ChatFileDto("b", "old.pdf", "application/pdf", 3_400_000, null, "~/.cache/otto-work/gone/old.pdf")),
        )
        for (isDark in listOf(false, true)) {
            shoot(out, "file-cards-${tone(isDark)}", rows, isDark)
        }
        assertTrue(File(out, "file-cards-light.png").length() > 0)
    }

    @Test
    fun `a dropped picture and file in the chat, more waiting on the composer, and the drop hint`() {
        val out = folder ?: return
        val dir = Files.createTempDirectory("dropped").toFile()
        val picture = File(dir, "login-crash.png").apply { writeBytes(mockScreenshot()) }
        val log = File(dir, "build-log.txt").apply { writeText("BUILD FAILED\n".repeat(LOG_LINES)) }
        val sent = ChatAttachment.join(
            text = "The login screen crashes after the update — screenshot and the build log.",
            attachments = listOf(ChatAttachment(name = picture.name, path = picture.path), ChatAttachment(name = log.name, path = log.path)),
        )
        val rows = DeskFixtures.chat + Row("d", ChatRole.Owner, sent, "", at("10:06"))
        for (isDark in listOf(false, true)) {
            shoot(out, "dropped-image-${tone(isDark)}", rows, isDark) { ui ->
                ui.outgoing += DeskOutgoing.Picture(name = "pasted-settings.png", png = mockScreenshot(hue = SECOND_HUE))
                ui.outgoing += DeskOutgoing.OnDisk(log)
            }
        }
        shoot(out, "drop-hint-light", DeskFixtures.chat, isDark = false) { ui -> ui.isDropping = true }
    }

    @Test
    fun `scrolled up to read, new messages wait behind the key`() {
        val out = folder ?: return
        val long = List(LONG_CHAT) { n ->
            Row("l$n", if (n % 2 == 0) ChatRole.Owner else ChatRole.Assistant, "Line $n of a long talk about the 2.4 release.", "", at("09:00") + n * MINUTE)
        }
        val more = List(NEW_LINES) { n -> Row("n$n", ChatRole.Assistant, "New line $n from Otto.", "", at("10:00") + n * MINUTE) }
        shoot(out, "new-messages-key-light", long, isDark = false, then = long + more)
    }

    private fun shoot(
        out: File,
        name: String,
        rows: List<Row>,
        isDark: Boolean,
        board: Board = DeskFixtures.chats,
        then: List<Row>? = null,
        desk: (DeskState) -> DeskState = { it },
        setUp: (DeskUi) -> Unit = {},
    ) {
        out.mkdirs()
        val state = desk(DeskFixtures.state(board).toDesk(DeskFixtures.now, DeskFixtures.timeZone).copy(appVersion = "1.0.0"))
        // The app keeps its rows in time order; the fixtures are not.
        val lines = { list: List<Row> -> list.sortedWith(compareBy(Row::at, Row::id)).toMessages(state.waiting, DeskFixtures.timeZone) }
        val messages = mutableStateOf(lines(rows))
        val ui = DeskUi().also(setUp)
        val page = DeskPage.Chat
        val layout = DeskLayout(MemoryLayoutStore())
        val actions = DeskActions()
        val entries = deskEntries(DeskContext(state, page, actions, layout, ui, CoroutineScope(Dispatchers.Unconfined), DeskHost()))
        val scene = ImageComposeScene(width = WIDE * SCALE, height = HIGH * SCALE, density = Density(SCALE.toFloat()), coroutineContext = Dispatchers.Unconfined) {
            DeskWindow(
                desk = state,
                page = page,
                messages = messages.value,
                problem = null,
                actions = actions,
                isDark = isDark,
                layout = layout,
                ui = ui,
                entries = entries,
            )
        }
        try {
            var nanos = scene.settle(0L)
            if (then != null) {
                // Up the thread, as a reader would with the wheel, then the new lines come.
                repeat(SCROLLS) {
                    scene.sendPointerEvent(PointerEventType.Move, Offset(THREAD_X * SCALE, THREAD_Y * SCALE))
                    scene.sendPointerEvent(PointerEventType.Scroll, Offset(THREAD_X * SCALE, THREAD_Y * SCALE), scrollDelta = Offset(0f, -WHEEL))
                    nanos = scene.settle(nanos, frames = 2)
                }
                messages.value = lines(then)
                nanos = scene.settle(nanos)
            }
            val png = scene.render(nanos).encodeToData(EncodedImageFormat.PNG)?.bytes
            assertTrue(png != null && png.isNotEmpty())
            File(out, "$name.png").writeBytes(png!!)
        } finally {
            scene.close()
        }
    }

    private fun ImageComposeScene.settle(from: Long, frames: Int = FRAMES): Long {
        var nanos = from
        repeat(frames) {
            render(nanos)
            nanos += FRAME_NANOS
            Thread.sleep(SETTLE_MS)
        }
        return nanos
    }

    /** A made-up screenshot: a bar, a card and a red error line. */
    private fun mockScreenshot(hue: Float = FIRST_HUE): ByteArray {
        val image = BufferedImage(SHOT_W, SHOT_H, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply {
            color = Color.getHSBColor(hue, 0.25f, 0.97f)
            fillRect(0, 0, SHOT_W, SHOT_H)
            color = Color.getHSBColor(hue, 0.6f, 0.55f)
            fillRect(0, 0, SHOT_W, SHOT_H / 8)
            color = Color.WHITE
            fillRoundRect(SHOT_W / 10, SHOT_H / 4, SHOT_W * 8 / 10, SHOT_H / 2, 24, 24)
            color = Color(0xD0, 0x30, 0x30)
            fillRoundRect(SHOT_W / 6, SHOT_H * 5 / 8, SHOT_W * 2 / 3, SHOT_H / 14, 12, 12)
            dispose()
        }
        return ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
    }

    private fun tone(isDark: Boolean) = if (isDark) "dark" else "light"

    private fun at(clock: String): Long = kotlin.time.Instant.parse("2026-11-20T${clock}:00Z").toEpochMilliseconds()

    private companion object {
        const val WIDE = 1280
        const val HIGH = 800
        const val SCALE = 2
        const val FRAMES = 14
        const val FRAME_NANOS = 100_000_000L
        const val SETTLE_MS = 50L
        const val LONG_CHAT = 40
        const val NEW_LINES = 3
        const val MINUTE = 60_000L
        const val SCROLLS = 6
        const val WHEEL = 6f
        const val THREAD_X = 900f
        const val THREAD_Y = 400f
        const val LOG_LINES = 900
        const val SHOT_W = 640
        const val SHOT_H = 400
        const val FIRST_HUE = 0.6f
        const val SECOND_HUE = 0.35f
    }
}
