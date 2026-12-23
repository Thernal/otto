package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import io.thernal.otto.core.designsystem.foundation.ot.OtDevice
import io.thernal.otto.core.designsystem.foundation.ot.OtThemeProvider
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A swipe over a terminal, on its picture: what the owner's eye follows while its computer is still far away. */
class OtTerminalSwipeTest {
    private var frame by mutableStateOf(screen(first = 100))
    private var isScrolling by mutableStateOf(false)
    private val told = mutableListOf<Int>()
    private var time = 0L

    @Test
    fun `the text goes with the finger and stays there when its frame comes`() {
        val scene = terminal()
        try {
            val before = scene.picture()
            val height = before.lineHeight()
            // The finger goes down by five lines; the gesture takes the first pixels to begin.
            scene.touch(PointerEventType.Press, y = START)
            var y = START
            while (told.sum() > -SWIPED) {
                y += 2f
                scene.touch(PointerEventType.Move, y = y)
                scene.picture(looks = 1)
                assertTrue(y < HEIGHT, "the swipe told of ${told.sum()} lines")
            }
            val pulled = scene.picture(looks = 2)
            val by = pulled.movedFrom(before)
            assertTrue(by in SWIPED * height..(SWIPED + 1) * height, "the text went $by pixels, a line has $height")
            assertEquals(before.prompt(height), pulled.prompt(height), "the prompt moved")

            frame = screen(first = 100 - SWIPED)
            val landed = scene.picture(looks = 20)
            assertEquals(by, landed.movedFrom(before), "the text jumped as its frame came")

            // Back over lines that were shown: they are there with no frame at all.
            repeat(SWIPED * height / 2) {
                y -= 2f
                scene.touch(PointerEventType.Move, y = y)
                scene.picture(looks = 1)
            }
            val back = scene.picture(looks = 2)
            assertTrue(back.movedFrom(before) in 0..height, "the text went ${back.movedFrom(before)} pixels")
            assertTrue(back.isDrawn(line = MOVING - 1, height = height), "the lines it came back over are blank")
        } finally {
            scene.close()
        }
    }

    @Test
    fun `the text stays where the finger left it until its frame comes, and goes back when none does`() {
        val scene = terminal()
        try {
            val before = scene.picture()
            val height = before.lineHeight()
            scene.touch(PointerEventType.Press, y = START)
            var y = START
            while (told.sum() > -SWIPED) {
                y += 2f
                scene.touch(PointerEventType.Move, y = y)
                scene.picture(looks = 1)
            }
            // It rests there first, so that it does not fly on.
            scene.picture(looks = 20)
            scene.touch(PointerEventType.Release, y = y)
            isScrolling = true
            val by = scene.picture(looks = 2).movedFrom(before)
            // Two seconds: a slow network.
            assertEquals(by, scene.picture(looks = 125).movedFrom(before), "the text went back before its frame came")

            isScrolling = false
            assertEquals(0, scene.picture(looks = 80).movedFrom(before), "nothing came, and the text stayed away")
            assertTrue(by >= SWIPED * height)
        } finally {
            scene.close()
        }
    }

    private fun terminal(): ImageComposeScene {
        return ImageComposeScene(width = WIDTH, height = HEIGHT, density = Density(1f)) {
            OtThemeProvider(isDark = true, device = OtDevice.Phone) {
                OtTerminalScreen(
                    frame = frame,
                    textSize = OT_TERMINAL_TEXT,
                    isFocused = false,
                    isScrolling = isScrolling,
                    onSize = { _, _ -> },
                    onScroll = { lines -> told += lines },
                    onTap = {},
                    onTextSize = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    private fun ImageComposeScene.touch(
        type: PointerEventType,
        y: Float,
    ) {
        sendPointerEvent(
            eventType = type,
            position = Offset(x = WIDTH / 2f, y = y),
            timeMillis = time,
            type = PointerType.Touch,
        )
    }

    private fun ImageComposeScene.picture(looks: Int = 10): Bitmap {
        var image = render(time * NANOS)
        repeat(looks) {
            time += 16
            image = render(time * NANOS)
            // A frame's lines are read off the main thread.
            Thread.sleep(5)
        }
        return Bitmap.makeFromImage(image)
    }

    /** Each line of pixels as one number, in the left part, where the text is. */
    private fun Bitmap.lines(): List<Int> {
        return (0 until height).map { y -> (0 until TEXT_WIDE).fold(0) { sum, x -> sum * 31 + getColor(x, y) } }
    }

    private fun Bitmap.movedFrom(before: Bitmap): Int {
        val (old, new) = before.lines() to lines()
        return (0 until HEIGHT / 2).maxBy { by ->
            (PROBED until PROBED + HEIGHT / 4).count { y -> old[y] == new[y + by] && old[y] != old[0] }
        }
    }

    /** How far apart two lines of text are: each line of the screen is the same but for its last digits. */
    private fun Bitmap.lineHeight(): Int {
        val head = (0 until height).map { y -> (0 until HEAD_WIDE).fold(0) { sum, x -> sum * 31 + getColor(x, y) } }
        return (8..40).maxBy { by ->
            (PROBED until PROBED + HEIGHT / 4).count { y ->
                head[y] == head[y + by] &&
                    head[y] != head[0]
            }
        }
    }

    private fun Bitmap.prompt(lineHeight: Int): List<Int> {
        return lines().subList((MOVING + 1) * lineHeight, (MOVING + 3) * lineHeight)
    }

    private fun Bitmap.isDrawn(
        line: Int,
        height: Int,
    ): Boolean {
        return lines().subList(line * height, (line + 1) * height).distinct().size > 2
    }

    private fun screen(first: Int): OtTerminalFrame {
        val rule = "─".repeat(COLS)
        val lines = (first until first + MOVING).map { n -> "line of text $n" } + listOf(rule, "❯ ", rule)
        return OtTerminalFrame(
            text = lines.joinToString(separator = "\n"),
            cols = COLS,
            rows = lines.size,
            cursor = OtTerminalFrame.Cursor(x = 2, y = MOVING + 1),
        )
    }

    private companion object {
        const val WIDTH = 400
        const val HEIGHT = 700
        const val COLS = 40
        const val MOVING = 30
        const val SWIPED = 5
        const val START = 100f
        const val PROBED = 60
        const val HEAD_WIDE = 60
        const val TEXT_WIDE = 200
        const val NANOS = 1_000_000L
    }
}
