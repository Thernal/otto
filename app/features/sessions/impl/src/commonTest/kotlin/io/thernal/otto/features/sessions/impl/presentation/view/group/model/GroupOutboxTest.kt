package io.thernal.otto.features.sessions.impl.presentation.view.group.model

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
        outbox.add(GroupOutbox.Item.Scroll(sessionId = "s", steps = -48))
        outbox.add(GroupOutbox.Item.Scroll(sessionId = "t", steps = 1))

        assertEquals(GroupOutbox.Item.Scroll(sessionId = "s", steps = -50), outbox.next())
        assertEquals(GroupOutbox.Item.Scroll(sessionId = "t", steps = 1), outbox.next())
        assertNull(outbox.next())
    }

    @Test
    fun `what is typed shows until it is on the screen`() {
        type("helo")
        val sent = checkNotNull(outbox.next())
        type("\u007flo")
        assertEquals("hello", outbox.typed("s"))
        assertEquals("", outbox.typed("t"))

        outbox.forget(sent)
        assertEquals("lo", outbox.typed("s"))
        type("\r")
        assertEquals("", outbox.typed("s"))
    }

    @Test
    fun `what was typed leaves with a frame drawn after its computer took it`() {
        type("ab")
        val sent = checkNotNull(outbox.next())
        // Drawn before the key was typed there, though it came after it was sent.
        outbox.shown(sessionId = "s", at = 90, hasMoved = true)
        outbox.taken(item = sent, at = 100)
        assertEquals("ab", outbox.typed("s"))
        // The program was not done yet: its spinner turned, the cursor stands.
        outbox.shown(sessionId = "s", at = 140, hasMoved = false)
        outbox.shown(sessionId = "t", at = 900, hasMoved = true)
        assertEquals("ab", outbox.typed("s"))
        outbox.shown(sessionId = "s", at = 180, hasMoved = true)
        assertEquals("", outbox.typed("s"))
    }

    @Test
    fun `a frame that came before its computer's answer takes what was typed along`() {
        type("a")
        val sent = checkNotNull(outbox.next())
        outbox.shown(sessionId = "s", at = 140, hasMoved = true)
        type("b")
        outbox.taken(item = sent, at = 100)
        assertEquals("b", outbox.typed("s"))
    }

    @Test
    fun `a frame well after a key counts though the cursor stands`() {
        type("a")
        outbox.taken(item = checkNotNull(outbox.next()), at = 100)
        outbox.shown(sessionId = "s", at = 400, hasMoved = false)
        assertEquals("", outbox.typed("s"))
    }

    private fun type(text: String) {
        outbox.add(GroupOutbox.Item.Input(sessionId = "s", text = text))
    }

    private fun sends(): List<String> {
        return generateSequence { outbox.next() }.filterIsInstance<GroupOutbox.Item.Input>().map { it.text }.toList()
    }
}
