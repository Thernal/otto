package io.thernal.otto.core.designsystem.components.ot

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import io.thernal.otto.core.designsystem.foundation.ot.OtDevice
import io.thernal.otto.core.designsystem.foundation.ot.OtThemeProvider
import kotlin.test.Test
import kotlin.test.assertEquals

class OtFieldTest {
    private var text by mutableStateOf("lantern")
    private var time = 0L

    @Test
    fun `the cursor starts after the text that is there`() {
        val focus = FocusRequester()
        val scene = ImageComposeScene(width = 400, height = 80, density = Density(1f)) {
            OtThemeProvider(isDark = true, device = OtDevice.Phone) {
                OtField(value = text, onValue = { next -> text = next }, placeholder = "", focusRequester = focus)
                LaunchedEffect(focus) { focus.requestFocus() }
            }
        }
        try {
            scene.look()
            scene.press(Key.Backspace)
            scene.press(Key.Backspace)
            assertEquals("lante", text)

            // Set from outside, and typed on.
            text = "la"
            scene.look()
            scene.press(Key.Backspace)
            assertEquals("l", text)
        } finally {
            scene.close()
        }
    }

    @OptIn(InternalComposeUiApi::class)
    private fun ImageComposeScene.press(key: Key) {
        sendKeyEvent(KeyEvent(key = key, type = KeyEventType.KeyDown))
        sendKeyEvent(KeyEvent(key = key, type = KeyEventType.KeyUp))
        look()
    }

    private fun ImageComposeScene.look() {
        repeat(3) {
            time += 16_000_000L
            render(time)
        }
    }
}
