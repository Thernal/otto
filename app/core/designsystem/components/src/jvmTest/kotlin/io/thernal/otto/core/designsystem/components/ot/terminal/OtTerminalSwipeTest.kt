package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.foundation.ot.OtDevice
import io.thernal.otto.core.designsystem.foundation.ot.OtThemeProvider
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A swipe over a terminal, on its picture: what the owner's eye follows while its computer is still far away. */
class OtTerminalSwipeTest {
    private var frame by mutableStateOf(screen(first = 100))
    private var history by mutableStateOf<OtTerminalHistory?>(null)
    private var isScrolledThere by mutableStateOf(false)
    private val told = mutableListOf<Int>()
    private val asked = mutableListOf<Int>()
    private val scroll = OtTerminalScroll()
    private val chosen = mutableListOf<Int>()
    private var taps = 0
    private var sight: OtTerminalSight? = null
    private var marks by mutableStateOf(OtTerminalMarks())
    private var height by mutableStateOf(HEIGHT)
    private var time = 0L

    @Test
    fun `the text goes with the finger and nothing else moves it`() {
        history = history(first = 1, last = 129)
        val scene = terminal()
        try {
            val before = scene.picture(looks = 30)
            val height = before.lineHeight()
            val by = scene.swipe(pixels = SWIPED * height, before = before)
            val swiped = scene.picture(looks = 2)
            assertEquals(before.prompt(height), swiped.prompt(height), "the prompt moved")
            assertTrue(swiped.isDrawn(line = 0, height = height), "the lines it uncovered are blank")

            // Its program writes on, line by line and then a screen at once, and its lines come anew.
            repeat(4) { more ->
                frame = screen(first = 101 + more)
                assertEquals(by, scene.picture(looks = 5).movedFrom(before), "the text moved as more was written")
            }
            frame = screen(first = 200)
            assertEquals(by, scene.picture(looks = 5).movedFrom(before), "the text moved as another screen came")
            history = history(first = 1, last = 229)
            assertEquals(by, scene.picture(looks = 30).movedFrom(before), "the text moved as its lines came anew")
            assertEquals(emptyList(), told, "its computer was told")

            scroll.toEnd()
            assertTrue(scroll.isAtEnd)
            assertTrue(scene.picture(looks = 2).movedFrom(before) != by, "it did not go back to the end")
        } finally {
            scene.close()
        }
    }

    @Test
    fun `a flung text flies one way and stays where it stops`() {
        history = history(first = 1, last = 129)
        val scene = terminal()
        try {
            scene.picture(looks = 30)
            var y = START
            scene.touch(PointerEventType.Press, y = y)
            repeat(8) {
                y += 12f
                scene.picture(looks = 1)
                scene.touch(PointerEventType.Move, y = y)
            }
            scene.touch(PointerEventType.Release, y = y)
            val left = List(200) {
                scene.picture(looks = 1)
                scroll.left
            }
            assertEquals(left.sortedDescending(), left, "it went back")
            assertTrue(left.first() - left.last() > SWIPED, "it did not fly: $left")
            assertEquals(1, left.takeLast(20).distinct().size, "it does not stop")
            assertEquals(emptyList(), told)
        } finally {
            scene.close()
        }
    }

    @Test
    fun `lines not known here are asked for, all there may be near the first`() {
        val scene = terminal()
        try {
            val before = scene.picture()
            val height = before.lineHeight()
            scene.touch(PointerEventType.Press, y = START)
            scene.touch(PointerEventType.Move, y = START + SWIPED * height)
            scene.touch(PointerEventType.Move, y = START + (SWIPED + 1) * height)
            assertEquals(0, scene.picture().movedFrom(before), "it went where no line is known")
            assertEquals(listOf(OT_TERMINAL_HISTORY), asked)

            history = history(first = 1, last = 129)
            scene.picture(looks = 30)
            assertEquals(listOf(OT_TERMINAL_HISTORY, 2000), asked)
        } finally {
            scene.close()
        }
    }

    @Test
    fun `a program that gives no lines is told, and its text moves in its frames alone`() {
        isScrolledThere = true
        val scene = terminal()
        try {
            val before = scene.picture()
            val height = before.lineHeight()
            var y = START
            scene.touch(PointerEventType.Press, y = y)
            while (told.sum() > -SWIPED) {
                y += 2f
                scene.touch(PointerEventType.Move, y = y)
                assertEquals(0, scene.picture(looks = 1).movedFrom(before), "the text moved by itself")
                assertTrue(y < HEIGHT, "the swipe told of ${told.sum()} lines")
            }
            frame = screen(first = 100 - SWIPED)
            assertEquals(SWIPED * height, scene.picture().movedFrom(before))
        } finally {
            scene.close()
        }
    }

    @Test
    fun `a line keeps its number while the terminal is scrolled and written on, and a tap gives the one under it`() {
        history = history(first = 1, last = 129)
        marks = OtTerminalMarks(isChoosing = true)
        val scene = terminal()
        try {
            val before = scene.picture(looks = 40)
            val height = before.lineHeight()
            fun numberOf(text: String): Int = checkNotNull(sight).let { seen -> seen.first + seen.rows.indexOf(text) }
            assertTrue("❯" !in checkNotNull(sight).rows, "the prompt is not to be chosen")
            val number = numberOf(text = "line of text 105")
            scene.tap(y = 5.5f * height)
            assertEquals(listOf(number), chosen)

            scene.swipe(pixels = SWIPED * height, before = before)
            scene.touch(PointerEventType.Release, y = START)
            frame = screen(first = 103)
            scene.picture(looks = 60)
            assertEquals(number, numberOf(text = "line of text 105"))
            scene.tap(y = (MOVING + 1.5f) * height)
            assertEquals(listOf(number), chosen, "the prompt was chosen")
            assertEquals(0, taps, "a tap was the terminal's own too")
        } finally {
            scene.close()
        }
    }

    @Test
    fun `a chosen line the keyboard would hide stays in sight until it is let go`() {
        history = history(first = 1, last = 129)
        marks = OtTerminalMarks(isChoosing = true)
        height = HEIGHT
        val scene = terminal()
        try {
            scene.picture(looks = 40)
            val number = checkNotNull(sight).let { seen -> seen.first + seen.rows.indexOf("line of text 102") }
            marks = OtTerminalMarks(
                byLine = mapOf(number to OtTerminalMark(kind = OtTerminalMark.Kind.Chosen)),
                isChoosing = true,
            )
            height = HEIGHT / 3
            scene.picture(looks = 40)
            assertTrue(!scroll.isAtEnd, "it is under the keyboard")
            marks = OtTerminalMarks()
            height = HEIGHT
            scene.picture(looks = 10)
            assertTrue(scroll.isAtEnd, "it did not go back")
        } finally {
            scene.close()
        }
    }

    private fun ImageComposeScene.tap(y: Float) {
        touch(PointerEventType.Press, y = y)
        picture(looks = 2)
        touch(PointerEventType.Release, y = y)
        // A second tap may follow for this long.
        picture(looks = 40)
    }

    /** The finger goes down until the text went [pixels] at least, and stays there; how far the text went. */
    private fun ImageComposeScene.swipe(
        pixels: Int,
        before: Bitmap,
    ): Int {
        var y = START
        touch(PointerEventType.Press, y = y)
        while (true) {
            val moved = picture(looks = 1).movedFrom(before)
            if (moved >= pixels) {
                return moved
            }
            y += 2f
            touch(PointerEventType.Move, y = y)
            assertTrue(y < HEIGHT, "the text went $moved pixels")
        }
    }

    private fun terminal(): ImageComposeScene {
        return ImageComposeScene(width = WIDTH, height = HEIGHT, density = Density(1f)) {
            OtThemeProvider(isDark = true, device = OtDevice.Phone) {
                OtTerminalScreen(
                    frame = frame,
                    textSize = OT_TERMINAL_TEXT,
                    isFocused = false,
                    scroll = scroll,
                    history = history,
                    onHistory = { lines -> asked += lines },
                    isScrolledThere = isScrolledThere,
                    onSize = { _, _ -> },
                    onScroll = { lines -> told += lines },
                    onTap = { taps++ },
                    marks = marks,
                    onSight = { seen -> sight = seen },
                    onLine = { number -> chosen += number },
                    onTextSize = {},
                    modifier = Modifier.fillMaxWidth().height(height.dp),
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

    private fun history(
        first: Int,
        last: Int,
    ): OtTerminalHistory {
        val rule = "─".repeat(COLS)
        val lines = (first..last).map { n -> "line of text $n" } + listOf(rule, "❯ ", rule)
        return OtTerminalHistory(
            text = lines.joinToString(separator = "\n"),
            cols = COLS,
            lines = OT_TERMINAL_HISTORY,
        )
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
