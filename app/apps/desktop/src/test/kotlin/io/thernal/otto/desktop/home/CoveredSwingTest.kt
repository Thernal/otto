package io.thernal.otto.desktop.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.components.ot.LocalOtTooltip
import io.thernal.otto.core.designsystem.components.ot.OtMenu
import io.thernal.otto.core.designsystem.components.ot.otDialogStyle
import io.thernal.otto.core.designsystem.foundation.ot.OtDevice
import io.thernal.otto.core.designsystem.foundation.ot.OtThemeProvider
import io.thernal.otto.core.designsystem.overlay.api.presentation.dialog.OverlayDialog
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.event.InputEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.JPanel
import javax.swing.SwingUtilities
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * What lies over a Swing view gets the mouse, not the view under it. Compose's own tests cannot see this: AWT chooses
 * who a press is for before Compose hears of it, so a real window is needed. It opens off the screen and never takes
 * the focus; the presses are posted to it, the machine's mouse is not touched.
 */
class CoveredSwingTest {
    private var swingPresses = 0
    private var overlayClicks = 0
    private var blending: String? = null

    @BeforeTest
    fun blend() {
        blending = System.getProperty(BLENDING)
        System.setProperty(BLENDING, "true")
    }

    @AfterTest
    fun unblend() {
        blending?.let { System.setProperty(BLENDING, it) } ?: System.clearProperty(BLENDING)
    }

    @Test
    fun `with nothing over it, the swing view gets the press`() {
        inWindow(content = {}) { window ->
            window.click(MIDDLE)
            assertEquals(expected = 1, actual = swingPresses)
        }
    }

    @Test
    fun `a dialog's button gets the press, and the view again once the dialog is gone`() {
        var isOpen by mutableStateOf(true)
        inWindow(
            content = {
                OverlayDialog(isVisible = isOpen, onDismissRequest = {}, style = otDialogStyle()) {
                    Box(Modifier.size(200.dp).clickable { overlayClicks++ })
                }
            },
        ) { window ->
            window.click(MIDDLE)
            assertEquals(expected = 1, actual = overlayClicks)
            assertEquals(expected = 0, actual = swingPresses)
            onSwing { isOpen = false }
            settle()
            window.click(MIDDLE)
            assertEquals(expected = 1, actual = swingPresses)
        }
    }

    @Test
    fun `a menu's item gets the press, and a press beside the menu closes it`() {
        var isOpen by mutableStateOf(true)
        inWindow(
            content = {
                if (isOpen) {
                    OtMenu(at = IntOffset(MENU_AT, MENU_AT), onDismiss = { isOpen = false }) {
                        Box(Modifier.size(100.dp).clickable { overlayClicks++ })
                    }
                }
            },
        ) { window ->
            window.click(Point(MENU_AT + INSIDE, MENU_AT + INSIDE))
            assertEquals(expected = 1, actual = overlayClicks)
            window.click(Point(WIDTH - INSIDE, HEIGHT - INSIDE))
            assertEquals(expected = false, actual = isOpen)
            assertEquals(expected = 0, actual = swingPresses)
            window.click(MIDDLE)
            assertEquals(expected = 1, actual = swingPresses)
        }
    }

    private fun inWindow(content: @Composable () -> Unit, check: (ComposeWindow) -> Unit) {
        if (GraphicsEnvironment.isHeadless()) {
            return
        }
        lateinit var window: ComposeWindow
        onSwing {
            window = ComposeWindow().apply {
                isUndecorated = true
                focusableWindowState = false
                setBounds(FAR, FAR, WIDTH, HEIGHT)
                setContent {
                    OtThemeProvider(isDark = true, device = OtDevice.Desk) {
                        CompositionLocalProvider(LocalOtTooltip provides { _, anchor -> anchor() }) {
                            DeskOverlays {
                                CoveredSwing(factory = ::swingView, modifier = Modifier.fillMaxSize())
                                content()
                            }
                        }
                    }
                }
                isVisible = true
            }
        }
        try {
            settle()
            check(window)
        } finally {
            onSwing { window.dispose() }
        }
    }

    private fun swingView(): JPanel {
        return JPanel().apply {
            addMouseListener(
                object : MouseAdapter() {
                    override fun mousePressed(event: MouseEvent) {
                        swingPresses++
                    }
                },
            )
        }
    }

    private fun ComposeWindow.click(at: Point) {
        post(id = MouseEvent.MOUSE_MOVED, at = at, held = 0)
        post(id = MouseEvent.MOUSE_PRESSED, at = at, held = InputEvent.BUTTON1_DOWN_MASK)
        post(id = MouseEvent.MOUSE_RELEASED, at = at, held = 0)
        settle()
    }

    private fun ComposeWindow.post(id: Int, at: Point, held: Int) {
        val isMove = id == MouseEvent.MOUSE_MOVED
        val button = if (isMove) {
            MouseEvent.NOBUTTON
        } else {
            MouseEvent.BUTTON1
        }
        val clicks = if (isMove) {
            0
        } else {
            1
        }
        onSwing {
            dispatchEvent(MouseEvent(this, id, System.currentTimeMillis(), held, at.x, at.y, clicks, false, button))
        }
    }

    private fun onSwing(action: () -> Unit) = SwingUtilities.invokeAndWait(action)

    /** Lets the frames and the overlays' enter and exit motion run. */
    private fun settle() = Thread.sleep(SETTLE_MS)

    private companion object {
        const val BLENDING = "compose.interop.blending"
        const val FAR = -4000
        const val WIDTH = 600
        const val HEIGHT = 400
        const val MENU_AT = 60
        const val INSIDE = 30
        const val SETTLE_MS = 700L
        val MIDDLE = Point(WIDTH / 2, HEIGHT / 2)
    }
}
