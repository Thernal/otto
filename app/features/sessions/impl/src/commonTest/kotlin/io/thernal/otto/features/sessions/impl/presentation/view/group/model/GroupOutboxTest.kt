package io.thernal.otto.features.sessions.impl.presentation.view.group.model

import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalTyped
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GroupOutboxTest {
    private val outbox = GroupOutbox()

    @Test
    fun `text typed in a row is one send, an Enter, an Escape and a paste their own`() {
        listOf("a", "b", "\r", "c", "\u001b", "d", "one\ntwo", "\u001b[A", "\u001b[A").forEach { text -> type(text) }

        assertEquals(listOf("ab", "\r", "c", "\u001b", "d", "one\ntwo", "\u001b[A\u001b[A"), sends())
    }

    @Test
    fun `turns of the wheel add up, each agent's by itself`() {
        outbox.add(GroupOutbox.Item.Scroll(sessionId = "s", steps = -3))
        outbox.add(GroupOutbox.Item.Scroll(sessionId = "s", steps = -40))
        outbox.add(GroupOutbox.Item.Scroll(sessionId = "s", steps = -9))
        outbox.add(GroupOutbox.Item.Scroll(sessionId = "t", steps = 1))

        // No more than its computer takes at once, none lost, and the second right behind the first.
        val first = checkNotNull(outbox.next())
        val second = checkNotNull(outbox.next())
        assertEquals(GroupOutbox.Item.Scroll(sessionId = "s", steps = -43), first)
        assertEquals(GroupOutbox.Item.Scroll(sessionId = "s", steps = -9), second)
        assertNull(outbox.next())
        outbox.landed(first)
        assertNull(outbox.next())
        outbox.landed(second)
        assertEquals(GroupOutbox.Item.Scroll(sessionId = "t", steps = 1), outbox.next())
        assertNull(outbox.next())
    }

    @Test
    fun `what is typed shows until it is on the screen`() {
        type("helo")
        val sent = checkNotNull(outbox.next())
        type("\u007flo")
        assertEquals("hello", outbox.typed("s").text)
        assertEquals("", outbox.typed("t").text)

        outbox.forget(sent)
        assertEquals("lo", outbox.typed("s").text)
        type("\r")
        assertEquals("", outbox.typed("s").text)
    }

    @Test
    fun `what was typed leaves with a frame drawn after its computer took it`() {
        type("ab")
        val sent = checkNotNull(outbox.next())
        // Drawn before the key was typed there, though it came after it was sent.
        outbox.shown(sessionId = "s", at = 90, hasMoved = true)
        outbox.taken(item = sent, at = 100)
        assertEquals("ab", outbox.typed("s").text)
        // The program was not done yet: its spinner turned, the cursor stands.
        outbox.shown(sessionId = "s", at = 140, hasMoved = false)
        outbox.shown(sessionId = "t", at = 900, hasMoved = true)
        assertEquals("ab", outbox.typed("s").text)
        outbox.shown(sessionId = "s", at = 180, hasMoved = true)
        assertEquals("", outbox.typed("s").text)
    }

    @Test
    fun `a frame that came before its computer's answer takes what was typed along`() {
        type("a")
        val sent = checkNotNull(outbox.next())
        outbox.shown(sessionId = "s", at = 140, hasMoved = true)
        type("b")
        outbox.taken(item = sent, at = 100)
        assertEquals("b", outbox.typed("s").text)
    }

    @Test
    fun `a frame well after a key counts though the cursor stands`() {
        type("a")
        outbox.taken(item = checkNotNull(outbox.next()), at = 100)
        outbox.shown(sessionId = "s", at = 400, hasMoved = false)
        assertEquals("", outbox.typed("s").text)
    }

    @Test
    fun `text goes behind text still on its way, a few at once, the rest together`() {
        val flying = listOf("a", "b", "c", "\u007f").map { text ->
            type(text)
            checkNotNull(outbox.next())
        }
        listOf("d", "e").forEach { text -> type(text) }
        assertNull(outbox.next())
        outbox.landed(flying.first())
        assertEquals(GroupOutbox.Item.Input(sessionId = "s", text = "de"), outbox.next())
    }

    @Test
    fun `an Enter waits for all before it and holds all after it`() {
        type("ls")
        val text = checkNotNull(outbox.next())
        type("\r")
        type("x")
        assertNull(outbox.next())
        outbox.landed(text)
        val enter = checkNotNull(outbox.next())
        assertEquals(GroupOutbox.Item.Input(sessionId = "s", text = "\r"), enter)
        assertNull(outbox.next())
        outbox.landed(enter)
        assertEquals(GroupOutbox.Item.Input(sessionId = "s", text = "x"), outbox.next())
    }

    @Test
    fun `a Backspace takes back what the frame holds too`() {
        listOf("\u007f", "\u007f", "a", "b", "\u007f", "\uD83D\uDE00", "\u007f").forEach { text -> type(text) }
        assertEquals(OtTerminalTyped(text = "a", back = 2), outbox.typed("s"))
        // After an Enter the line is another one: nothing of the frame is taken off it.
        listOf("\r", "\u007f", "c").forEach { text -> type(text) }
        assertEquals(OtTerminalTyped(text = "c", back = 0), outbox.typed("s"))
    }

    @Test
    fun `a frame that holds the first letters takes only those along`() {
        val sent = listOf("a", "b", "\u007f").map { text ->
            type(text)
            checkNotNull(outbox.next())
        }
        outbox.taken(item = sent[0], at = 100)
        outbox.taken(item = sent[1], at = 110)
        outbox.shown(sessionId = "s", at = 120, hasMoved = true, by = 1)
        assertEquals(OtTerminalTyped(), outbox.typed("s"))
        type("c")
        assertEquals("c", outbox.typed("s").text)
        // Moved by what was not typed here: as before, what its computer took by then is drawn.
        outbox.shown(sessionId = "s", at = 130, hasMoved = true, by = 9)
        assertEquals("c", outbox.typed("s").text)
    }

    private fun type(text: String) {
        outbox.add(GroupOutbox.Item.Input(sessionId = "s", text = text))
    }

    private fun sends(): List<String> {
        return generateSequence {
            outbox.next()?.also(
                outbox::landed,
            )
        }.filterIsInstance<GroupOutbox.Item.Input>().map { it.text }.toList()
    }
}
