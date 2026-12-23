package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.ui.text.AnnotatedString
import kotlin.test.Test
import kotlin.test.assertEquals

class OtTerminalPastTest {
    @Test
    fun `lines gone past are known when the text comes back`() {
        val end = lines(11..20)
        val further = lines(8..17)
        val up = OtTerminalPast(moving = 10).after(before = end, by = 3, moving = 10)

        assertEquals(3, moved(end, further))
        assertEquals(listOf("line 18", "line 19", "line 20"), up.newer.map { row -> row.plain })
        assertEquals(emptyList(), up.older)
        assertEquals("line 18", up.line(index = 10, rows = further)?.plain)
        assertEquals("line 8", up.line(index = 0, rows = further)?.plain)

        val down = up.after(before = further, by = -3, moving = 10)
        assertEquals(listOf("line 8", "line 9", "line 10"), down.older.map { row -> row.plain })
        assertEquals(emptyList(), down.newer)
        assertEquals("line 10", down.line(index = -1, rows = end)?.plain)
        assertEquals(null, down.line(index = -4, rows = end))
        // The same line keeps its number.
        assertEquals(0, down.first)
    }

    @Test
    fun `a prompt that grows takes lines off the end`() {
        val past = OtTerminalPast(moving = 5).after(before = lines(1..5), by = 0, moving = 3)

        assertEquals(listOf("line 4", "line 5"), past.newer.map { row -> row.plain })
        assertEquals(emptyList(), past.older)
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
