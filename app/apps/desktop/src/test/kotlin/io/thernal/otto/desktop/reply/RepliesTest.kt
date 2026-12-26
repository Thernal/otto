package io.thernal.otto.desktop.reply

import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.desktop.home.HomeState
import io.thernal.otto.desktop.home.HomeTerm
import io.thernal.otto.desktop.home.TermKind
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/** The comments on a reply: kept until the agent has them, sent alone or all together. */
class RepliesTest {
    private val prefs = Preferences.userRoot().node("io/thernal/otto/test-replies-${System.nanoTime()}")
    private val state = HomeState(prefs)
    private val sent = mutableListOf<Map<String, String>>()
    private var said = """{"messages":[{"id":"a1","text":"First.\nSecond.\nThird."}]}"""
    private val asked = mutableListOf<String?>()
    private var isRefused = false
    private val replies = Replies(CoroutineScope(Dispatchers.Unconfined), state) { name, args ->
        when {
            name == "replies" -> CommandResult.Done(said).also { asked += args["after"] }
            isRefused -> CommandResult.Failed("no such session")
            else -> CommandResult.Done("sent").also { sent += args }
        }
    }
    private val term = HomeTerm(key = "m/a", title = "Plan", state = OtStateKind.Done, now = "", kind = TermKind.Claude, macId = "m", sessionId = "a")
    private val reply: Reply get() = assertNotNull(replies.of(term))

    @AfterTest
    fun forget() = prefs.removeNode()

    @Test
    fun `a comment sent alone leaves the others`() {
        read()
        comment(0, "one")
        comment(2, "three")
        assertEquals(listOf(0, 2), reply.drafts)
        replies.sendOne(term, 2)
        assertEquals("On what you wrote:\n\n> Third.\nthree", sent.single()["text"])
        assertEquals(mapOf("macId" to "m", "sessionId" to "a"), sent.single() - "text")
        assertEquals(listOf(0), reply.drafts)
        reply.write(2)
        assertNull(reply.writing, "one the agent has is not written again")
    }

    @Test
    fun `all go in one message with the owner's words, the one being written too`() {
        read()
        comment(0, "one")
        reply.write(1)
        reply.type(1, "two")
        reply.words = "Good plan."
        replies.sendAll(term)
        assertEquals("Good plan.\n\nOn what you wrote:\n\n> First.\none\n\n> Second.\ntwo", sent.single()["text"])
        assertEquals("", reply.words)
        replies.sendAll(term)
        assertEquals(1, sent.size)
    }

    @Test
    fun `what the agent did not take stays`() {
        read()
        comment(0, "one")
        reply.words = "Good plan."
        isRefused = true
        replies.sendAll(term)
        assertEquals(listOf(0), reply.drafts)
        assertEquals("Good plan.", reply.words)
        assertEquals("Not sent: no such session", state.toast?.text)
        // Its question's menu would take the message for an answer.
        isRefused = false
        replies.sendAll(term.copy(state = OtStateKind.Ask, isAtMenu = true))
        assertEquals(0, sent.size)
        assertEquals(listOf(0), reply.drafts)
    }

    @Test
    fun `one that says it waits for the owner, at its prompt, takes them`() {
        read()
        comment(0, "one")
        comment(2, "three")
        val waits = term.copy(state = OtStateKind.Ask)
        replies.sendOne(waits, 0)
        replies.sendAll(waits)
        assertEquals(2, sent.size)
        assertEquals(emptyList(), reply.drafts)
    }

    @Test
    fun `older messages keep their lines and comments, sent or not, and only the new are asked for`() {
        read()
        comment(0, "one")
        comment(1, "two")
        replies.sendOne(term, 0)
        said = """{"messages":[{"id":"a2","text":"Another."}]}"""
        read()
        assertEquals(listOf(null, "a1"), asked)
        assertEquals(listOf("First.", "Second.", "Third.", "Another."), reply.lines.map { it.raw })
        assertEquals(setOf(0), reply.sent)
        comment(3, "four")
        replies.sendAll(term)
        assertEquals("On what you wrote:\n\n> Second.\ntwo\n\n> Another.\nfour", sent.last()["text"])
        // The same again, from a daemon that lost the message asked after.
        said = """{"messages":[{"id":"a1","text":"First.\\nSecond.\\nThird."},{"id":"a2","text":"Another."}]}"""
        read()
        assertEquals(4, reply.lines.size)
    }

    @Test
    fun `a shell has no reply`() = runBlocking {
        replies.read(term.copy(key = "shell:1", kind = TermKind.Shell, sessionId = null))
        assertNull(replies.of(term.copy(key = "shell:1")))
    }

    private fun read() = runBlocking { replies.read(term) }

    private fun comment(line: Int, text: String) {
        reply.write(line)
        reply.type(line, text)
        reply.leave()
    }
}
