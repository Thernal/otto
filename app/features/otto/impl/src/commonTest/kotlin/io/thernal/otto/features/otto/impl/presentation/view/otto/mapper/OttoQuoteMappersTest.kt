package io.thernal.otto.features.otto.impl.presentation.view.otto.mapper

import io.thernal.otto.features.otto.impl.domain.model.OttoReply
import io.thernal.otto.features.otto.impl.domain.model.OttoReplyAuthor
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageKind
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoQuoteAuthor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OttoQuoteMappersTest {
    @Test
    fun `markup is dropped and whitespace is collapsed`() {
        val quote = "## Plan\n\n- **first**   step\n> a `quoted`\tline\n".toOttoQuote()

        assertEquals("Plan first step a quoted line", quote)
    }

    @Test
    fun `a quote of 280 characters stays whole`() {
        val text = "a".repeat(QUOTE_MAX)

        assertEquals(text, text.toOttoQuote())
    }

    @Test
    fun `a longer quote is cut to 280 characters ending with an ellipsis`() {
        val quote = "word ".repeat(100).toOttoQuote()

        assertEquals(QUOTE_MAX, quote.length)
        assertEquals("…", quote.takeLast(1))
    }

    @Test
    fun `a message is quoted whole or by the words selected and carries its author and task`() {
        val worker = item(kind = OttoMessageKind.Worker, text = "Report\n done", replyTaskId = "t1")

        assertEquals(
            OttoReply(messageId = "m1", text = "Report done", author = OttoReplyAuthor.Worker, taskId = "t1"),
            worker.toOttoReply(),
        )
        assertEquals("done", worker.toOttoReply(selected = " done\n").text)
        assertEquals(OttoReplyAuthor.Owner, item(kind = OttoMessageKind.Owner).toOttoReply().author)
        assertEquals(OttoReplyAuthor.Otto, item(kind = OttoMessageKind.Otto).toOttoReply().author)
        assertEquals(OttoReplyAuthor.Event, item(kind = OttoMessageKind.Event).toOttoReply().author)
        assertNull(item(kind = OttoMessageKind.Otto).toOttoReply().taskId)
    }

    @Test
    fun `a stored reply is quoted with its author`() {
        val reply = OttoReply(messageId = "m1", text = "x", author = OttoReplyAuthor.Otto, taskId = "t1")

        assertEquals(OttoQuoteAuthor.Otto, reply.toOttoQuoteItem().author)
        assertEquals("x", reply.toOttoQuoteItem().text)
    }

    private fun item(
        kind: OttoMessageKind,
        text: String = "text",
        replyTaskId: String? = null,
    ): OttoMessageItem {
        return OttoMessageItem(
            id = "m1",
            kind = kind,
            text = text,
            time = "09:00",
            source = null,
            delivery = null,
            replyTaskId = replyTaskId,
        )
    }
}
