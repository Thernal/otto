@file:OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)

package io.thernal.otto.desktop.desk

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import io.thernal.otto.core.designsystem.foundation.theme.DsThemeProvider
import io.thernal.otto.desktop.Outcome
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat

/** The agent's chat in a real scene: where the keys go as it opens at each point, and what each sends to whom. */
class DeskAgentPaneTest {
    private val sent = mutableListOf<String>()
    private val actions = DeskActions(
        agent = DeskAgentActions(
            onSend = { agent, text, files -> record("send ${agent.ref.sessionId} $text${files.joinToString("") { " +" + it.name }}") },
            onChoose = { agent, label -> record("choose ${agent.ref.sessionId} $label") },
            onEscape = { agent -> record("escape ${agent.ref.sessionId}") },
        ),
    )

    @Test
    fun `an ask opens with Otto's pick under the keys, and the arrows move it`() {
        open(DeskPointFixtures.ask) {
            press(Key.Enter)
            press(Key.DirectionDown)
            press(Key.Enter)
        }
        assertEquals(listOf("choose d At the question card", "choose d At the end of the chat"), sent)
    }

    @Test
    fun `a permission opens on yes, and Esc hides the choices`() {
        open(DeskPointFixtures.permission) {
            press(Key.Enter)
            press(Key.Escape)
            press(Key.Enter)
        }
        assertEquals(listOf("choose d Yes"), sent)
    }

    @Test
    fun `at a stuck screen Esc goes to the screen`() {
        open(DeskPointFixtures.screen) {
            press(Key.Enter)
            press(Key.Escape)
        }
        assertEquals(listOf("choose d Use this server", "escape d"), sent)
    }

    @Test
    fun `words in the input go to this agent, not to a choice`() {
        val ui = DeskUi()
        ui.draftOf(DeskPointFixtures.ask.ref).value = "Neither"
        open(DeskPointFixtures.ask, ui) { press(Key.Enter) }
        assertEquals(listOf("send d Neither"), sent)
        assertEquals("", ui.draftOf(DeskPointFixtures.ask.ref).value)
    }

    @Test
    fun `a failed send keeps the words`() {
        val ui = DeskUi()
        ui.draftOf(DeskPointFixtures.ask.ref).value = "Neither"
        val failing = DeskActions(agent = DeskAgentActions(onSend = { _, _, _ -> Outcome.Failed("busy") }))
        open(DeskPointFixtures.ask, ui, failing) { press(Key.Enter) }
        assertEquals("Neither", ui.draftOf(DeskPointFixtures.ask.ref).value)
    }

    /** Pictures of the chat landed at each point, into `OTTO_SHOTS`. */
    @Test
    fun `each point, light and dark`() {
        val out = System.getenv("OTTO_SHOTS")?.takeIf { it.isNotBlank() }?.let(::File) ?: return
        out.mkdirs()
        val points = listOf(
            "ask" to DeskPointFixtures.ask,
            "permission" to DeskPointFixtures.permission,
            "screen" to DeskPointFixtures.screen,
            "failure" to DeskPointFixtures.failure,
            "result" to DeskPointFixtures.result,
        )
        val lines = (1..30).map {
            val kind = DeskAgentLineKind.entries[it % DeskAgentLineKind.entries.size]
            DeskAgentLine("$it", kind, "Line $it of the transcript", "13:$it", "via Otto".takeIf { _ -> kind == DeskAgentLineKind.Owner })
        }
        for ((name, agent) in points) {
            for (isDark in listOf(false, true)) {
                val chat = DeskAgentChat(ref = agent.ref, lines = lines, isLoaded = true)
                open(agent, chat = chat, isDark = isDark) { scene ->
                    val image = scene.render(2_000_000_000L).encodeToData(EncodedImageFormat.PNG)!!
                    File(out, "desktop-agent-$name-${if (isDark) "dark" else "light"}.png").writeBytes(image.bytes)
                }
            }
        }
    }

    private fun record(what: String): Outcome {
        sent += what
        return Outcome.Done
    }

    private fun open(
        agent: DeskAgentItem,
        ui: DeskUi = DeskUi(),
        actions: DeskActions = this.actions,
        chat: DeskAgentChat = DeskAgentChat(),
        isDark: Boolean = false,
        use: Driver.(ImageComposeScene) -> Unit,
    ) {
        val scene = ImageComposeScene(width = 1600, height = 1400, density = Density(2f), coroutineContext = Dispatchers.Unconfined) {
            DsThemeProvider(isDark = isDark, textFont = DeskFont, isFlat = true) {
                DeskAgentPane(agent, chat, actions, ui)
            }
        }
        val driver = Driver(scene)
        try {
            driver.frames()
            driver.use(scene)
        } finally {
            scene.close()
        }
    }

    private class Driver(private val scene: ImageComposeScene) {
        private var nanos = 0L

        fun frames() = repeat(5) {
            nanos += 100_000_000L
            scene.render(nanos)
        }

        fun press(key: Key) {
            val code = if (key == Key.Enter) '\n'.code else 0
            scene.sendKeyEvent(KeyEvent(key = key, type = KeyEventType.KeyDown, codePoint = code))
            scene.sendKeyEvent(KeyEvent(key = key, type = KeyEventType.KeyUp))
            frames()
        }
    }
}
