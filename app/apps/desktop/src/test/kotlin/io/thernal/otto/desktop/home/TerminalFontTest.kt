package io.thernal.otto.desktop.home

import java.awt.Font
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame

/** Which font draws a sign in the desktop's terminal. */
class TerminalFontTest {
    private val own = terminalFont()

    private fun fontOf(text: String): Font = own.orSystemsFor(text.toCharArray(), 0, text.length)

    @Test
    fun `what the terminal's font has is drawn with it`() {
        listOf("a", "ə", "❯", "●", "─").forEach { sign -> assertSame(own, fontOf(sign), sign) }
    }

    @Test
    fun `Claude Code's signs it has not come from the system's at the same size`() {
        listOf("⏺", "✻", "⎿", "⏵", "✔", "✅").forEach { sign ->
            assertFalse(own.canDisplay(sign.codePointAt(0)), sign)
            val font = fontOf(sign)
            assertEquals(Font.MONOSPACED, font.name, sign)
            assertEquals(own.size2D, font.size2D, sign)
        }
    }
}
