package io.thernal.otto.desktop.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.IntOffset
import io.thernal.otto.core.designsystem.components.ot.LocalOtTooltip
import io.thernal.otto.core.designsystem.components.ot.OtMenu
import io.thernal.otto.core.designsystem.components.ot.OtMenuItem
import io.thernal.otto.core.designsystem.components.ot.OtRow
import io.thernal.otto.core.designsystem.foundation.ot.OtDevice
import io.thernal.otto.core.designsystem.foundation.ot.OtThemeProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.Dispatchers

/** A row's menu opens on the right button, and the left one still opens the row. */
@OptIn(ExperimentalComposeUiApi::class)
class MenuGestureTest {
    @Test
    fun `the right button opens a row's menu`() {
        var menuAt: Offset? = null
        var clicks = 0
        val scene = ImageComposeScene(width = 300, height = 60, coroutineContext = Dispatchers.Unconfined) {
            OtThemeProvider(isDark = true, device = OtDevice.Desk) {
                CompositionLocalProvider(LocalOtTooltip provides { _, content -> content() }) {
                    OtRow(title = "Design", onClick = { clicks++ }, onMenu = { menuAt = it })
                }
            }
        }
        try {
            scene.render(0)
            val at = Offset(40f, 12f)
            scene.press(at, PointerButton.Secondary, PointerButtons(isSecondaryPressed = true))
            scene.release(at, PointerButton.Secondary)
            assertNotNull(menuAt)
            assertEquals(0, clicks)
            scene.press(at, PointerButton.Primary, PointerButtons(isPrimaryPressed = true))
            scene.release(at, PointerButton.Primary)
            scene.render(FRAME)
            assertEquals(1, clicks)
        } finally {
            scene.close()
        }
    }

    @Test
    fun `a menu opens in the window's own tree, where the pointer was`() {
        var picked = 0
        val scene = ImageComposeScene(width = 400, height = 300, coroutineContext = Dispatchers.Unconfined) {
            OtThemeProvider(isDark = true, device = OtDevice.Desk) {
                DeskOverlays {
                    Box(Modifier.fillMaxSize()) {
                        OtMenu(at = IntOffset(60, 40), onDismiss = {}) {
                            OtMenuItem("Rename", onClick = { picked++ })
                        }
                    }
                }
            }
        }
        try {
            repeat(SETTLE_FRAMES) { frame -> scene.render(frame * FRAME) }
            val item = Offset(100f, 60f)
            scene.press(item, PointerButton.Primary, PointerButtons(isPrimaryPressed = true))
            scene.release(item, PointerButton.Primary)
            scene.render(SETTLE_FRAMES * FRAME)
            assertEquals(1, picked)
        } finally {
            scene.close()
        }
    }

    private fun ImageComposeScene.press(at: Offset, button: PointerButton, buttons: PointerButtons) {
        sendPointerEvent(PointerEventType.Move, at, type = PointerType.Mouse)
        sendPointerEvent(PointerEventType.Press, at, type = PointerType.Mouse, buttons = buttons, button = button)
    }

    private fun ImageComposeScene.release(at: Offset, button: PointerButton) {
        sendPointerEvent(PointerEventType.Release, at, type = PointerType.Mouse, buttons = PointerButtons(), button = button)
    }

    private companion object {
        const val FRAME = 16_000_000L
        const val SETTLE_FRAMES = 20
    }
}
