@file:OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)

package io.thernal.otto.desktop.desk

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.core.designsystem.foundation.theme.DsThemeProvider
import io.thernal.otto.desktop.agent.NewAgentModel
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat

/** The new agent's chat in a real scene: the "/" menu and the start from the keys. */
class DeskNewAgentPaneTest {
    private val starts = mutableListOf<Map<String, String>>()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val model = NewAgentModel { name, args ->
        if (name == "agentStart") {
            starts += args
            CommandResult.Done("""{"sessionId":"s"}""")
        } else {
            CommandResult.Done("""{"repos":[{"hub":"Otto","name":"app","path":"~/Otto/app","present":true,"account":"personal"}]}""")
        }
    }
    private val computer = DeskComputer(id = "m1", name = "Studio", isOnline = true, isThis = true, used = 9, budget = 8)
    private val actions = DeskNewAgentActions(
        onDraft = model::draft,
        onOpen = model::open,
        onChoose = { scope.launch { model.choose(it) } },
        onDismissPicker = model::dismissPicker,
        onStart = model::start,
    )

    @Test
    fun `slash opens an option, the arrows and enter pick it, and the command key with enter starts`() {
        open {
            model.draft("/model")
            frames()
            press(Key.Enter)
            press(Key.DirectionDown)
            press(Key.Enter)
            press(Key.Enter, isCommand = true)
        }
        assertEquals(listOf(mapOf("macId" to "m1", "repo" to "app", "model" to "sonnet")), starts)
    }

    @Test
    fun `Esc puts a raised list away`() {
        open {
            model.open(DeskNewOption.Model)
            frames()
            press(Key.Escape)
        }
        assertEquals(null, model.state.value.picker)
    }

    /** Pictures of the new chat, into `OTTO_SHOTS`. */
    @Test
    fun `the new chat, light and dark`() {
        val out = System.getenv("OTTO_SHOTS")?.takeIf { it.isNotBlank() }?.let(::File) ?: return
        out.mkdirs()
        for (isDark in listOf(false, true)) {
            for (draft in listOf("", "/")) {
                model.reset()
                open(isDark) { scene ->
                    model.draft(draft)
                    frames()
                    val image = scene.render(2_000_000_000L).encodeToData(EncodedImageFormat.PNG)!!
                    val name = "desktop-new-${if (draft.isEmpty()) "start" else "slash"}-${if (isDark) "dark" else "light"}.png"
                    File(out, name).writeBytes(image.bytes)
                }
            }
        }
    }

    private fun open(isDark: Boolean = false, use: Driver.(ImageComposeScene) -> Unit) {
        runBlocking { model.show(DeskPage.NewAgent(), listOf(computer)) }
        val ui = DeskUi()
        val scene = ImageComposeScene(width = 1600, height = 1400, density = Density(2f), coroutineContext = Dispatchers.Unconfined) {
            DsThemeProvider(isDark = isDark, textFont = DeskFont, isFlat = true) {
                val chat by model.state.collectAsState()
                DeskNewAgentPane(chat, actions, ui)
            }
        }
        try {
            val driver = Driver(scene)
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

        fun press(key: Key, isCommand: Boolean = false) {
            val isMac = System.getProperty("os.name").startsWith("Mac")
            scene.sendKeyEvent(
                KeyEvent(
                    key = key,
                    type = KeyEventType.KeyDown,
                    isMetaPressed = isCommand && isMac,
                    isCtrlPressed = isCommand && !isMac,
                ),
            )
            scene.sendKeyEvent(KeyEvent(key = key, type = KeyEventType.KeyUp))
            frames()
        }
    }
}
