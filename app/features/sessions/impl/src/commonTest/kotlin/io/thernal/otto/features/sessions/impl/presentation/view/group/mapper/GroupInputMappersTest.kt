package io.thernal.otto.features.sessions.impl.presentation.view.group.mapper

import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalFrame
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GroupInputMappersTest {
    @Test
    fun `a change of the field is what was taken back, then what was written`() {
        assertEquals("a", " a".typedSince(" "))
        assertEquals("\u007f", "".typedSince(" "))
        assertEquals("\u007f\u007fhe", " the".typedSince(" teh"))
        assertEquals("", " the".typedSince(" the"))
        // An emoji is one character, also when the next one begins with the same half.
        assertEquals("\u007f", "a".typedSince("a\uD83D\uDE00"))
        assertEquals("\u007f\uD83D\uDE01", "\uD83D\uDE01".typedSince("\uD83D\uDE00"))
    }

    @Test
    fun `Ctrl and Alt change the first character`() {
        assertEquals("\u0003", "c".withHeld(isCtrl = true, isAlt = false))
        assertEquals("\u0012x", "Rx".withHeld(isCtrl = true, isAlt = false))
        assertEquals("\u001bp", "p".withHeld(isCtrl = false, isAlt = true))
        assertEquals("5", "5".withHeld(isCtrl = true, isAlt = false))
    }

    @Test
    fun `a line that asks for a password is known`() {
        assertTrue(frame(text = "$ sudo ls\nPassword:", y = 1).asksSecret())
        assertFalse(frame(text = "Password:\n$ ls", y = 1).asksSecret())
    }

    private fun frame(
        text: String,
        y: Int,
    ) = OtTerminalFrame(text = text, cols = 40, rows = 10, cursor = OtTerminalFrame.Cursor(x = 2, y = y))
}
