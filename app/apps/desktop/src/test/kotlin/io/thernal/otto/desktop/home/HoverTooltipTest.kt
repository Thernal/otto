package io.thernal.otto.desktop.home

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import io.thernal.otto.core.designsystem.components.ot.OtHoverTooltip
import io.thernal.otto.core.designsystem.components.ot.OtIconButton
import io.thernal.otto.core.designsystem.components.ot.OtRename
import io.thernal.otto.core.designsystem.components.ot.OtRow
import io.thernal.otto.core.designsystem.foundation.ot.OtDevice
import io.thernal.otto.core.designsystem.foundation.ot.OtThemeProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat

/** What stands on a thing while the pointer rests on it, and a title written where it stands. */
@OptIn(InternalComposeUiApi::class)
class HoverTooltipTest {
    private var nanos = 0L

    @Test
    fun `a tooltip stays for as long as the pointer rests`() {
        val scene = scene {
            OtHoverTooltip(text = "Its whole name", modifier = Modifier.padding(start = 40.dp, top = 20.dp)) {
                Box(Modifier.size(60.dp, 30.dp))
            }
        }
        try {
            val empty = scene.frame()
            scene.sendPointerEvent(PointerEventType.Move, Offset(60f, 30f), type = PointerType.Mouse)
            repeat(OPENING) { scene.frame() }
            val shown = scene.frame()
            assertFalse(shown.contentEquals(empty))
            repeat(RESTING) { assertTrue(scene.frame().contentEquals(shown)) }
            scene.sendPointerEvent(PointerEventType.Move, Offset(250f, 150f), type = PointerType.Mouse)
            repeat(OPENING) { scene.frame() }
            assertTrue(scene.frame().contentEquals(empty))
        } finally {
            scene.close()
        }
    }

    @Test
    fun `keys that come under the pointer leave the row as high and can be pressed`() {
        val heights = mutableListOf<Int>()
        var pressed = 0
        val scene = scene {
            val hover = remember { MutableInteractionSource() }
            val isHovered by hover.collectIsHoveredAsState()
            OtRow(
                title = "atlas",
                onClick = {},
                end = if (isHovered) {
                    { OtIconButton(Lucide.Plus, "New terminal", onClick = { pressed++ }, modifier = Modifier.size(20.dp)) }
                } else {
                    null
                },
                modifier = Modifier.hoverable(hover).onSizeChanged { size -> heights += size.height },
            )
        }
        try {
            scene.frame()
            val key = Offset(282f, 15f)
            scene.sendPointerEvent(PointerEventType.Move, key, type = PointerType.Mouse)
            repeat(3) { scene.frame() }
            scene.sendPointerEvent(PointerEventType.Press, key, type = PointerType.Mouse, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, key, type = PointerType.Mouse, button = PointerButton.Primary)
            scene.frame()
            assertEquals(1, heights.distinct().size, "the row's heights: $heights")
            assertEquals(1, pressed)
        } finally {
            scene.close()
        }
    }

    @Test
    fun `a title written over is kept with Enter and left with Esc`() {
        var kept: String? = null
        var cancelled = 0
        val rename = OtRename(onDone = { kept = it }, onCancel = { cancelled++ })
        val write = { last: Key ->
            val scene = scene { OtRow(title = "Claude", onClick = {}, rename = rename) }
            try {
                repeat(OPENING) { scene.frame() }
                // All of the title is chosen: one Backspace empties it.
                listOf(Key.Backspace, last).forEach { key ->
                    scene.sendKeyEvent(KeyEvent(key = key, type = KeyEventType.KeyDown))
                    scene.sendKeyEvent(KeyEvent(key = key, type = KeyEventType.KeyUp))
                    scene.frame()
                }
            } finally {
                scene.close()
            }
        }
        write(Key.Escape)
        assertEquals(null to 1, kept to cancelled)
        write(Key.Enter)
        assertEquals("" to 1, kept to cancelled)
    }

    private fun scene(content: @androidx.compose.runtime.Composable () -> Unit) =
        ImageComposeScene(width = 300, height = 200, coroutineContext = Dispatchers.Unconfined) {
            OtThemeProvider(isDark = true, device = OtDevice.Desk) {
                DeskOverlays { content() }
            }
        }

    private fun ImageComposeScene.frame(): ByteArray {
        Thread.sleep(FRAME_MS)
        nanos += FRAME_MS * 1_000_000L
        return checkNotNull(render(nanos).encodeToData(EncodedImageFormat.PNG)).bytes
    }

    private companion object {
        const val FRAME_MS = 50L
        const val OPENING = 30
        const val RESTING = 40
    }
}
