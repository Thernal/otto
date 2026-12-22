package io.thernal.otto.core.designsystem.components.composer

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DsComposerTextTest {
    @Test
    fun `the caller's text a frame late does not take back the words typed`() {
        // The keyboard types a word a letter at a time; the caller's state still holds an older text.
        val typed = DsComposerText.of(text = "").type("S").type("Sa").type("Sal").type("Sala").type("Salam")

        val shown = typed.caller(text = "Sal")

        assertEquals("Salam", shown.field.text)
        assertEquals(TextRange(5), shown.field.selection)
        assertEquals(listOf("Sala", "Salam"), shown.sent)
    }

    @Test
    fun `a reply typed while the caller lags is sent whole once it catches up`() {
        val typed = DsComposerText.of(text = "")
            .type("Bu").caller(text = "")
            .type("Bu nədir").caller(text = "Bu")
            .type("Bu nədir.").caller(text = "Bu nədir")

        val caught = typed.caller(text = "Bu nədir.")

        assertEquals("Bu nədir.", caught.field.text)
        assertTrue(caught.sent.isEmpty())
    }

    @Test
    fun `a text the caller set itself replaces the field - cleared after a send`() {
        val typed = DsComposerText.of(text = "").type("Salam").caller(text = "Salam")

        val sent = typed.caller(text = "")

        assertEquals(TextFieldValue(text = "", selection = TextRange(0)), sent.field)
    }

    @Test
    fun `a draft put back by the caller takes the field with the cursor at its end`() {
        val restored = DsComposerText.of(text = "").caller(text = "Plan the day")

        assertEquals("Plan the day", restored.field.text)
        assertEquals(TextRange(12), restored.field.selection)
    }

    @Test
    fun `a cursor move sends nothing to the caller`() {
        val typed = DsComposerText.of(text = "Salam").caller(text = "Salam")

        val moved = typed.edited(next = typed.field.copy(selection = TextRange(2)))

        assertEquals(TextRange(2), moved.field.selection)
        assertTrue(moved.sent.isEmpty())
    }

    @Test
    fun `the same caller text looked at twice changes nothing`() {
        val typed = DsComposerText.of(text = "").type("a").type("ab")

        val once = typed.caller(text = "a")

        assertEquals(once, once.caller(text = "a"))
        assertEquals("ab", once.field.text)
    }

    private fun DsComposerText.type(text: String): DsComposerText {
        return edited(next = TextFieldValue(text = text, selection = TextRange(text.length)))
    }
}
