package io.thernal.otto.features.sessions.impl.presentation.view.group.components

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import io.thernal.otto.features.sessions.impl.presentation.view.group.mapper.typedSince
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/** A keyboard is started over whenever the field's text is not what it wrote: that is what these hold down. */
class GroupInputTest {
    private var field = EmptyField
    private val typed = StringBuilder()

    @Test
    fun `quick typing and taking back leaves the field as the keyboard wrote it`() {
        "salam dünya ".forEach { char -> keyboard(field.text + char) }
        repeat(6) { keyboard(field.text.dropLast(1)) }

        assertEquals("salam dünya " + "\u007f".repeat(6), typed.toString())
    }

    @Test
    fun `a held Backspace goes on past what was typed`() {
        keyboard(field.text + "ab")
        repeat(100) { keyboard(field.text.dropLast(1)) }

        assertEquals("ab" + "\u007f".repeat(100), typed.toString())
    }

    @Test
    fun `the field is empty again after an Enter and once its filler is used up`() {
        write(field.text + "ls")
        write(field.text + "\n")
        assertSame(EmptyField, field)
        while (field.text.length > 1 && typed.length < 1000) {
            write(field.text.dropLast(1))
            if (field === EmptyField) {
                break
            }
        }
        assertSame(EmptyField, field)
    }

    @Test
    fun `the cursor stays at the end`() {
        val moved = field.copy(selection = TextRange(3))

        assertEquals(TextRange(field.text.length), moved.afterTyping(typed = "").selection)
    }

    /** What a keyboard does: its text is what the field keeps. */
    private fun keyboard(text: String) {
        write(text)
        assertEquals(text, field.text)
    }

    private fun write(text: String) {
        val new = text.typedSince(field.text)
        typed.append(new)
        field = TextFieldValue(text = text, selection = TextRange(text.length)).afterTyping(typed = new)
    }
}
