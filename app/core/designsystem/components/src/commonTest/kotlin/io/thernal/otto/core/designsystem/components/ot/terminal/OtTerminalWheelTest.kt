package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.ui.text.AnnotatedString
import kotlin.test.Test
import kotlin.test.assertEquals

class OtTerminalWheelTest {
    private val told = mutableListOf<Int>()
    private val wheel = OtTerminalWheel(onScroll = { lines -> told += lines })
    private val past = OtTerminalPast(moving = 10)

    @Test
    fun `the text goes with the finger and its computer is told of whole lines`() {
        repeat(7) { wheel.turn(lines = 0.5f) }

        assertEquals(listOf(-1, -1, -1), told)
        assertEquals(3.5f, wheel.shift(past))
    }

    @Test
    fun `a frame with the lines leaves them where the finger has them`() {
        wheel.turn(lines = 3.5f)
        wheel.moved(lines = 2)
        assertEquals(1.5f, wheel.pull)
        // The program wrote two lines meanwhile.
        wheel.moved(lines = -2)
        assertEquals(1.5f, wheel.pull)
        // It went further than asked.
        wheel.moved(lines = 4)
        assertEquals(0f, wheel.pull)
    }

    @Test
    fun `another text is not pulled`() {
        wheel.turn(lines = -6f)
        wheel.moved(lines = null)

        assertEquals(0f, wheel.pull)
        assertEquals(listOf(6), told)
    }

    @Test
    fun `the lines in sight are the known ones it uncovers and those still there`() {
        assertEquals(0..9, wheel.lines(past))
        val known = past.copy(older = terminalRows(AnnotatedString("a\nb\nc\nd")))
        wheel.turn(lines = 2.5f)
        assertEquals(-3..7, wheel.lines(known))
        assertEquals(0..7, wheel.lines(past))
        // Some of the text stays in sight.
        wheel.turn(lines = 30f)
        assertEquals(7f, wheel.shift(known))
        assertEquals(0..2, wheel.lines(past))
    }
}
