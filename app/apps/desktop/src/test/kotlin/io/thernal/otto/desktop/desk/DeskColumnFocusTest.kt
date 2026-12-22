package io.thernal.otto.desktop.desk

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers

/** The column in the real window: once it is given the keys, the arrows move over it and Enter opens. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class DeskColumnFocusTest {
    @Test
    fun `the focused column takes the arrows and enter opens the row`() {
        val ui = DeskUi()
        var page: DeskPage by mutableStateOf(DeskPage.Chat)
        val actions = DeskActions(onPage = { page = it })
        val scene = ImageComposeScene(width = 1280, height = 800, density = Density(1f), coroutineContext = Dispatchers.Unconfined) {
            DeskWindow(
                desk = DeskAgentsFixtures.desk,
                page = page,
                messages = emptyList(),
                problem = null,
                actions = actions,
                ui = ui,
            )
        }
        var nanos = 0L
        fun frames() = repeat(5) {
            nanos += 100_000_000L
            scene.render(nanos)
        }
        fun press(key: Key) {
            scene.sendKeyEvent(KeyEvent(key = key, type = KeyEventType.KeyDown))
            scene.sendKeyEvent(KeyEvent(key = key, type = KeyEventType.KeyUp))
            frames()
        }
        try {
            frames()
            ui.focusColumn()
            frames()
            press(Key.DirectionDown)
            press(Key.DirectionDown)
            press(Key.Enter)
            assertEquals(DeskPage.Agent(DeskAgentRef("m1", "a")), page)
            press(Key.DirectionDown)
            press(Key.Enter)
            assertEquals(DeskPage.Agent(DeskAgentRef("m1", "b")), page)
        } finally {
            scene.close()
        }
    }
}
