package io.thernal.otto.desktop.desk

import androidx.compose.runtime.mutableStateOf
import io.thernal.otto.core.daemon.ChatReplyTo
import io.thernal.otto.desktop.Outcome
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

class DeskDraftTest {
    @Test
    fun `the draft stays when the send fails and goes when it succeeds`() = runBlocking {
        val draft = mutableStateOf("Hello")
        sendDraft(draft, DeskActions(onSend = { _, _, _ -> Outcome.Failed("offline") }))
        assertEquals("Hello", draft.value)
        sendDraft(draft, DeskActions(onSend = { _, _, _ -> Outcome.Done }))
        assertEquals("", draft.value)
    }

    @Test
    fun `words typed while the send was on its way are not cleared`() = runBlocking {
        val draft = mutableStateOf("Hello")
        sendDraft(draft, DeskActions(onSend = { _, _, _ ->
            draft.value = "Hello again"
            Outcome.Done
        }))
        assertEquals("Hello again", draft.value)
    }

    @Test
    fun `the reply goes with the words and is dropped once they are taken, kept when they are not`() = runBlocking {
        val quote = ChatReplyTo(messageId = "1-0000", text = "Which screens?", author = "otto", taskId = "t1")
        val sent = mutableListOf<ChatReplyTo?>()
        var done = 0
        val draft = mutableStateOf("The orders list")
        sendDraft(draft, DeskActions(onSend = { _, _, reply -> sent += reply; Outcome.Failed("offline") }), "t1", replyTo = quote) { done++ }
        assertEquals(0, done)
        sendDraft(draft, DeskActions(onSend = { _, _, reply -> sent += reply; Outcome.Done }), "t1", replyTo = quote) { done++ }
        assertEquals(listOf<ChatReplyTo?>(quote, quote), sent)
        assertEquals(1, done)
    }
}
