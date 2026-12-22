package io.thernal.otto.desktop.desk

import io.thernal.otto.core.daemon.ChatReplyTo
import io.thernal.otto.core.daemon.ChatRole
import io.thernal.otto.core.protocol.ChatAttachment
import io.thernal.otto.desktop.Row
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeskReplyTest {
    private val quote = ChatReplyTo("1-0000", "Which screens?", "otto", "auto")

    private fun lines(vararg rows: Row) = rows.toList().toMessages(emptySet(), DeskFixtures.timeZone)

    @Test
    fun `a quote is plain words on one line`() {
        assertEquals("Report · done the admin panel v1", quoteWords("**Report · done**\n\n- the   admin panel\n> `v1`"))
        assertEquals("Title Body", quoteWords("# Title\n\nBody"))
    }

    @Test
    fun `a quote is cut at 280 characters with an ellipsis, and not before`() {
        assertEquals("a".repeat(280), quoteWords("a".repeat(280)))
        val cut = quoteWords("word ".repeat(100))
        assertTrue(cut.length <= 280 && cut.endsWith("…"))
        assertEquals(280, quoteSelection("x".repeat(500)).length)
    }

    @Test
    fun `a selection is kept as chosen but for its whitespace`() {
        assertEquals("**not** stripped here", quoteSelection("  **not**\n  stripped   here "))
    }

    @Test
    fun `a message is quoted with its author and task`() {
        val messages = lines(
            Row("o", ChatRole.Owner, "Hansı ekranlar?", "", 1),
            Row("a", ChatRole.Assistant, "Only the **orders** list.", "", 2, "auto"),
            Row("e", ChatRole.Event, "Spares worker resumed.", "", 4),
        )
        val quotes = messages.associate { it.id to it.toQuote() }
        assertEquals(ChatReplyTo("o", "Hansı ekranlar?", "owner", null), quotes["o"])
        assertEquals(ChatReplyTo("a", "Only the orders list.", "otto", "auto"), quotes["a"])
        assertEquals("event", quotes["e"]?.author)
        assertEquals("Only the", messages[1].toQuote(selected = "Only\nthe")?.text)
    }

    @Test
    fun `a message of files only is quoted by the first file's name, the question a task waits on not at all`() {
        val text = ChatAttachment.join("", listOf(ChatAttachment(name = "log.txt", path = "/tmp/log.txt")))
        assertEquals("log.txt", lines(Row("f", ChatRole.Owner, text, "", 1)).single().toQuote()?.text)
        val waiting = DeskMessage("waiting:t1", DeskMessageKind.Otto, "Keep v1?", "", "t1")
        assertNull(waiting.toQuote())
    }

    @Test
    fun `the quote of a row reaches its line`() {
        val line = lines(Row("r", ChatRole.Owner, "Bunu da", "", 1, replyTo = quote)).single()
        assertEquals(quote, line.replyTo)
        assertNull(lines(Row("p", ChatRole.Owner, "Plain", "", 1)).single().replyTo)
    }

    @Test
    fun `the author labels`() {
        assertEquals(listOf("You", "Otto", "Worker", "Event", "Message"), listOf("owner", "otto", "worker", "event", "robot").map { it.authorLabel() })
    }

    @Test
    fun `a reply is kept until it is cancelled`() {
        val ui = DeskUi()
        ui.startReply(quote)
        ui.openChat()
        assertEquals(quote, ui.reply)
        ui.cancelReply()
        assertNull(ui.reply)
        ui.startReply(quote)
        ui.cancelReply()
        assertNull(ui.reply)
    }
}
