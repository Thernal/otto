package io.thernal.otto.desktop.desk

import androidx.compose.runtime.mutableStateOf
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
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.composer.DsComposer
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.foundation.theme.DsThemeProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers

/** The desk's composer: Enter sends, Shift+Enter is a new line in the draft. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class DeskComposerKeysTest {
    @Test
    fun `enter sends the draft and shift with enter starts a new line`() {
        val draft = mutableStateOf("Hi")
        var sent = 0
        val scene = ImageComposeScene(width = WIDTH, height = HEIGHT, density = Density(1f), coroutineContext = Dispatchers.Unconfined) {
            DsThemeProvider(isDark = false) {
                DsComposer(
                    text = draft,
                    onChange = { draft.value = it },
                    onSend = { sent++ },
                    placeholder = "Message Otto",
                    description = "Message Otto",
                    sendIcon = Lucide.ArrowUp,
                    sendDescription = "Send",
                    density = DsDensity.Desk,
                )
            }
        }
        try {
            scene.render()
            // A click at the field's far end (the composer is the scene's top 32 px) focuses it, the cursor after the text.
            val end = Offset(x = WIDTH * 0.7f, y = FIELD_MIDDLE)
            scene.sendPointerEvent(
                eventType = PointerEventType.Press,
                position = end,
                buttons = PointerButtons(isPrimaryPressed = true),
                button = PointerButton.Primary,
            )
            scene.sendPointerEvent(eventType = PointerEventType.Release, position = end, button = PointerButton.Primary)
            scene.render()

            scene.sendKeyEvent(enter(isShift = true))
            scene.render()
            assertEquals("Hi\n", draft.value)
            assertEquals(0, sent)

            scene.sendKeyEvent(enter(isShift = false))
            scene.render()
            assertEquals(1, sent)
            assertEquals("Hi\n", draft.value)
        } finally {
            scene.close()
        }
    }

    private fun enter(isShift: Boolean): KeyEvent {
        return KeyEvent(key = Key.Enter, type = KeyEventType.KeyDown, codePoint = '\n'.code, isShiftPressed = isShift)
    }

    private companion object {
        const val WIDTH = 480
        const val HEIGHT = 120
        const val FIELD_MIDDLE = 16f
    }
}
