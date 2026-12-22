package io.thernal.otto.desktop.home

import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals

class ClipboardSequencesTest {
    private val copied = mutableListOf<String>()
    private val sequences = ClipboardSequences(copied::add)

    private fun base64(text: String) = Base64.getEncoder().encodeToString(text.toByteArray())

    @Test
    fun `a selection is copied with its letters intact and is not printed`() {
        assertEquals("ab", sequences.pass("a\u001b]52;c;${base64("ə ş ğ\nsecond")}\u0007b"))
        assertEquals("", sequences.pass("\u001b]52;;${base64("«ı»")}\u001b\\"))
        assertEquals(listOf("ə ş ğ\nsecond", "«ı»"), copied)
    }

    @Test
    fun `a sequence cut at every character is still one`() {
        val printed = "x\u001b]52;c;${base64("ə")}\u0007\u001b[31my".map { sequences.pass(it.toString()) }.joinToString("")
        assertEquals("x\u001b[31my", printed)
        assertEquals(listOf("ə"), copied)
    }

    @Test
    fun `other sequences pass as they came`() {
        val text = "\u001b]0;title\u0007\u001b]5;x\u0007\u001b\u001b]8;;u\u001b\\ə"
        assertEquals(text, sequences.pass(text))
        assertEquals(emptyList(), copied)
    }

    @Test
    fun `a question for the clipboard and broken text copy nothing`() {
        assertEquals("", sequences.pass("\u001b]52;c;?\u0007\u001b]52;c;%%\u0007\u001b]52;c;\u0007"))
        assertEquals(emptyList(), copied)
    }
}
