package io.thernal.otto.desktop.reply

import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.desktop.home.HomePage
import io.thernal.otto.desktop.home.HomeState
import io.thernal.otto.desktop.home.HomeTerm
import io.thernal.otto.desktop.home.TermKind
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** The comments on a reply: kept until the agent has them, sent alone or all together. */
class RepliesTest {
    private val prefs = Preferences.userRoot().node("io/thernal/otto/test-replies-${System.nanoTime()}")
    private val state = HomeState(prefs)
    private val sent = mutableListOf<Map<String, String>>()
    private var said = """{"messages":[{"id":"a1","text":"First.\nSecond.\nThird."}]}"""
    private var isRefused = false
    private val replies = Replies(CoroutineScope(Dispatchers.Unconfined), state) { name, args ->
        when {
            name == "lastReply" -> CommandResult.Done(said)
            isRefused -> CommandResult.Failed("no such session")
            else -> CommandResult.Done("sent").also { sent += args }
        }
    }
    private val term = HomeTerm(key = "m/a", title = "Plan", state = OtStateKind.Done, now = "", kind = TermKind.Claude, macId = "m", sessionId = "a")
    private val reply: Reply get() = assertNotNull(replies.of(term))

    @AfterTest
    fun forget() = prefs.removeNode()

    @Test
    fun `a comment sent alone leaves the others, and the last one sent goes back to the terminal`() {
        open()
        comment(1, "one")
        comment(3, "three")
        assertEquals(listOf(1, 3), reply.drafts)
        replies.sendOne(term, 3)
        assertEquals("On your last reply:\n\n> Third.\nthree", sent.single()["text"])
        assertEquals(mapOf("macId" to "m", "sessionId" to "a"), sent.single() - "text")
        assertEquals(listOf(1), reply.drafts)
        assertEquals(term.key, state.shownReply)
        replies.sendOne(term, 1)
        assertNull(state.shownReply)
        assertEquals(HomePage.Group(GROUP), state.page)
    }

    @Test
    fun `all go in one message with the owner's words, the one being written too`() {
        open()
        comment(1, "one")
        reply.write(2)
        reply.type(2, "two")
        reply.words = "Good plan."
        replies.sendAll(term)
        assertEquals("Good plan.\n\nOn your last reply:\n\n> First.\none\n\n> Second.\ntwo", sent.single()["text"])
        assertEquals("", reply.words)
        assertNull(state.shownReply)
        replies.sendAll(term)
        assertEquals(1, sent.size)
    }

    @Test
    fun `what the agent did not take stays`() {
        open()
        comment(1, "one")
        reply.words = "Good plan."
        isRefused = true
        replies.sendAll(term)
        assertEquals(listOf(1), reply.drafts)
        assertEquals("Good plan.", reply.words)
        assertEquals("Not sent: no such session", state.toast?.text)
        // Its question's menu would take the message for an answer.
        isRefused = false
        replies.sendAll(term.copy(state = OtStateKind.Ask))
        assertEquals(0, sent.size)
        assertEquals(listOf(1), reply.drafts)
    }

    @Test
    fun `a newer reply waits until the comments on this one are gone`() {
        open()
        comment(2, "two")
        said = """{"messages":[{"id":"a2","text":"Another."}]}"""
        open()
        assertEquals("a1", reply.id)
        reply.remove(2)
        open()
        assertEquals("a2", reply.id)
    }

    @Test
    fun `a line of the terminal opens its comment, and Esc leaves it, then the page`() {
        state.showTerm(GROUP, term.key)
        replies.openAt(GROUP, term, "  Second.")
        assertEquals(term.key, state.shownReply)
        assertEquals(2, reply.writing)
        reply.type(2, "two")
        replies.escape(term)
        assertEquals(listOf(2), reply.drafts)
        assertTrue(state.isPageLeft)
        replies.escape(term)
        assertNull(state.shownReply)
        assertEquals(term.key, state.tabOf[GROUP])
        replies.openAt(GROUP, term, "not a line of it")
        assertNull(state.shownReply)
    }

    @Test
    fun `the way back leads from a reply to its terminal, and forward to the reply`() {
        state.showTerm(GROUP, term.key)
        open()
        state.back()
        assertNull(state.shownReply)
        state.forward()
        assertEquals(term.key, state.shownReply)
    }

    private fun open() = replies.open(GROUP, term)

    private fun comment(line: Int, text: String) {
        reply.write(line)
        reply.type(line, text)
        reply.leave()
    }

    private companion object {
        const val GROUP = "m/Atlas"
    }
}
