package io.thernal.otto.desktop.desk

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import io.thernal.otto.core.daemon.ChatReplyTo
import io.thernal.otto.core.daemon.ChatRole
import io.thernal.otto.desktop.Row
import io.thernal.otto.desktop.layout.DeskLayout
import io.thernal.otto.desktop.layout.MemoryLayoutStore
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat

/** The reply chip above the composer and the owner's bubble that quotes; writes PNGs to `OTTO_SHOTS` when it is set. */
@OptIn(ExperimentalComposeUiApi::class)
class DeskReplyRenderTest {
    private val folder = System.getenv("OTTO_SHOTS")?.takeIf { it.isNotBlank() }?.let(::File)
    private val question = ChatReplyTo(
        messageId = "3",
        text = "Yalnız sifarişlər siyahısı. Bir buraxılış da v1-də saxlayaq? The admin panel still calls /v1/orders, so the old " +
            "endpoint has to live one more release, or the panel breaks the day the new one ships.",
        author = "otto",
        taskId = "auto",
    )
    private val own = ChatReplyTo(messageId = "2", text = "Hansı ekranlar hələ v1-dədir?", author = "owner")

    @Test
    fun `the chip above the composer, light and dark`() {
        val out = folder ?: return
        for (isDark in listOf(false, true)) {
            shoot(out, "desktop-chip-${tone(isDark)}", DeskFixtures.chat, isDark) { it.startReply(question) }
        }
        shoot(out, "desktop-chip-you-light", DeskFixtures.chat, isDark = false) { it.startReply(own) }
    }

    @Test
    fun `an owner's bubble quoting a message, light and dark`() {
        val out = folder ?: return
        val rows = DeskFixtures.chat + listOf(
            Row("q1", ChatRole.Owner, "Bəli, bir buraxılış saxlayaq.", "", at("10:03"), "auto", replyTo = question),
            Row("q2", ChatRole.Owner, "Bunu da yoxla.", "", at("10:04"), replyTo = own),
        )
        for (isDark in listOf(false, true)) {
            shoot(out, "desktop-quoted-bubble-${tone(isDark)}", rows, isDark)
        }
    }

    private fun shoot(out: File, name: String, rows: List<Row>, isDark: Boolean, setUp: (DeskUi) -> Unit = {}) {
        out.mkdirs()
        val state = DeskFixtures.state(DeskFixtures.chats).toDesk(DeskFixtures.now, DeskFixtures.timeZone).copy(appVersion = "1.0.0")
        val messages = rows.sortedWith(compareBy(Row::at, Row::id)).toMessages(state.waiting, DeskFixtures.timeZone)
        val ui = DeskUi().also(setUp)
        val layout = DeskLayout(MemoryLayoutStore())
        val actions = DeskActions()
        val entries = deskEntries(DeskContext(state, DeskPage.Chat, actions, layout, ui, CoroutineScope(Dispatchers.Unconfined), DeskHost()))
        val scene = ImageComposeScene(width = WIDE * SCALE, height = HIGH * SCALE, density = Density(SCALE.toFloat()), coroutineContext = Dispatchers.Unconfined) {
            DeskWindow(
                desk = state,
                page = DeskPage.Chat,
                messages = mutableStateOf(messages).value,
                problem = null,
                actions = actions,
                isDark = isDark,
                layout = layout,
                ui = ui,
                entries = entries,
            )
        }
        try {
            var nanos = 0L
            repeat(FRAMES) {
                scene.render(nanos)
                nanos += FRAME_NANOS
                Thread.sleep(SETTLE_MS)
            }
            val png = scene.render(nanos).encodeToData(EncodedImageFormat.PNG)?.bytes
            assertTrue(png != null && png.isNotEmpty())
            File(out, "$name.png").writeBytes(png!!)
        } finally {
            scene.close()
        }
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
    }
}
