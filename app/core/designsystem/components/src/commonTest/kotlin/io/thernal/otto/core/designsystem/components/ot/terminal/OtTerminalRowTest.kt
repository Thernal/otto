package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import io.thernal.otto.core.designsystem.components.ot.ansiText
import io.thernal.otto.core.designsystem.foundation.ot.OtDark
import io.thernal.otto.core.designsystem.foundation.ot.OtLight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OtTerminalRowTest {
    @Test
    fun `a Backspace takes back no more than what stands after the prompt`() {
        fun before(
            line: String,
            column: Int = line.length,
        ) = terminalRows(AnnotatedString(line)).first().writtenBefore(column = column)
        assertEquals(5, before("❯ salam"))
        assertEquals(6, before("❯ salam", column = 8))
        assertEquals(3, before("│ > abc"))
        assertEquals(6, before("me@desk ~ % ls -la"))
        assertEquals(4, before("  next"))
        assertEquals(0, before("❯ "))
        assertEquals(0, before(""))
    }

    @Test
    fun `every character keeps its column, whatever face draws it`() {
        val row = rows("⏺ a✻b✅c✔").single()

        // The star is another face's in one cell, the tick an emoji in two: blanks hold their places.
        assertEquals("● a b  c√", row.text.text)
        assertEquals(listOf(3 to 1, 5 to 2), row.fitted.map { glyph -> glyph.column to glyph.cells })
        assertEquals("⏺ a✻b✅c✔", row.plain)
    }

    @Test
    fun `a painted stretch is as long as its cells, over a line's end too`() {
        val (first, second) = rows("\u001b[48;2;10;20;30mab \nc\u001b[49md")

        assertEquals(listOf(OtTerminalRow.Ground(column = 0, cells = 3, color = Color(10, 20, 30))), first.grounds)
        assertEquals(listOf(OtTerminalRow.Ground(column = 0, cells = 1, color = Color(10, 20, 30))), second.grounds)
    }

    @Test
    fun `a dark terminal's white reads on the light theme`() {
        val ink = ansiText(text = "\u001b[38;2;255;255;255mwhite", colors = OtLight).spanStyles.single().item.color

        assertTrue(ink.luminance() < 0.3f, "$ink")
        val kept = ansiText(text = "\u001b[38;2;255;255;255mwhite", colors = OtDark).spanStyles.single().item.color
        assertEquals(Color.White, kept)
    }

    @Test
    fun `a link's sequence leaves its words alone`() {
        assertEquals("a link", rows("a \u001b]8;;https://otto\u0007link\u001b]8;;\u0007").single().plain)
    }

    private fun rows(text: String): List<OtTerminalRow> = terminalRows(ansiText(text = text, colors = OtDark))
}
