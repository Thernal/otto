package io.thernal.otto.desktop.home

import kotlin.test.Test
import kotlin.test.assertEquals

class TrackpadLinesTest {
    private val trackpad = TrackpadLines()

    @Test
    fun `the text goes as far as the fingers`() {
        // 200 pixels up in steps of 5, over lines of 20.
        val lines = (0 until 40).sumOf { step -> trackpad.lines(precise = -0.5, whole = step % 2 * -1, time = step * 8L, lineHeight = 20)!! }

        assertEquals(-10, lines)
    }

    @Test
    fun `a quick swipe loses nothing`() {
        trackpad.lines(precise = 0.1, whole = 0, time = 0, lineHeight = 20)

        assertEquals(6, trackpad.lines(precise = 12.0, whole = 12, time = 8, lineHeight = 20))
    }

    @Test
    fun `a wheel with notches stays as it was`() {
        assertEquals(null, trackpad.lines(precise = 0.1, whole = 1, time = 0, lineHeight = 20))
        assertEquals(null, trackpad.lines(precise = 3.0, whole = 3, time = 40, lineHeight = 20))
    }
}
