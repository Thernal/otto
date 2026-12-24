package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.ui.text.AnnotatedString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OtTerminalPastTest {
    @Test
    fun `lines that went up are over the screen and keep their numbers`() {
        val past = OtTerminalPast(moving = 10).after(before = lines(1..10), by = -3, moving = 10)

        assertEquals(listOf("line 1", "line 2", "line 3"), past.older.map { row -> row.plain })
        assertEquals(3, past.first)
        assertEquals("line 3", past.line(index = -1, rows = lines(4..13))?.plain)
        assertEquals("line 4", past.line(index = 0, rows = lines(4..13))?.plain)
        assertEquals(null, past.line(index = -4, rows = lines(4..13)))

        val back = past.after(before = lines(4..13), by = 1, moving = 10)
        assertEquals(listOf("line 1", "line 2"), back.older.map { row -> row.plain })
        assertEquals(2, back.first)
    }

    @Test
    fun `another text goes under the one before, and what was between is missing`() {
        val past = OtTerminalPast(moving = 5).after(before = lines(1..5), by = null, moving = 5)

        assertEquals(lines(1..5), past.older)
        assertEquals(5, past.first)
        assertFalse(past.isWhole)

        val whole = past.with(history = lines(1..40) + rows("────────────", "❯ "), rows = lines(36..40))
        assertEquals(lines(1..35), whole.older)
        assertTrue(whole.isWhole)
    }

    @Test
    fun `the lines above are those over the screen's own, the last such place`() {
        val history = rows("", "") + lines(1..5) + lines(1..5) + rows("", "")
        val past = OtTerminalPast(moving = 5).with(history = history, rows = lines(1..5))

        assertEquals(lines(1..5), past.older)
        // Written on meanwhile, so far that nothing is the same.
        val other = OtTerminalPast(moving = 3).with(history = lines(1..9), rows = lines(20..22))
        assertEquals(lines(1..6), other.older)
    }

    @Test
    fun `only what is over the prompt moves`() {
        val rule = "─".repeat(30)
        val screen = rows("one", "two", "three", "four", rule, "❯ hi", rule, "  auto mode")

        assertEquals(4, movingLines(lines = screen, cursor = OtTerminalFrame.Cursor(x = 4, y = 5), rows = 8))
        assertEquals(8, movingLines(lines = screen, cursor = null, rows = 8))
        val shell = rows("$ ls", "a", "b", "$ ")
        assertEquals(20, movingLines(lines = shell, cursor = OtTerminalFrame.Cursor(x = 2, y = 3), rows = 20))
    }

    @Test
    fun `another text has not moved`() {
        assertEquals(null, moved(lines(1..10), lines(50..60)))
        assertEquals(0, moved(lines(1..10), lines(1..9) + rows("✻ Working")))
        assertEquals(-2, moved(lines(1..10), lines(3..10) + rows("new", "newer")))
        assertEquals(3, moved(lines(11..20), lines(8..17)))
    }

    private fun moved(
        before: List<OtTerminalRow>,
        after: List<OtTerminalRow>,
    ): Int? {
        return linesMoved(before = before, was = before.size, after = after, now = after.size)
    }

    private fun lines(range: IntRange): List<OtTerminalRow> = range.flatMap { n -> rows("line $n") }

    private fun rows(vararg lines: String): List<OtTerminalRow> {
        return terminalRows(AnnotatedString(lines.joinToString(separator = "\n")))
    }
}
