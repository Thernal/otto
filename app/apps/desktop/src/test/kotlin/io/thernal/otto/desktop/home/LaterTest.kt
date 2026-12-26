package io.thernal.otto.desktop.home

import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.core.protocol.AgentRepoDto
import io.thernal.otto.core.protocol.AgentStatus
import io.thernal.otto.core.protocol.LiveSessionDto
import io.thernal.otto.core.protocol.LiveState
import io.thernal.otto.desktop.board.Board
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the owner put off: where it waits, what comes before it, and what ends it. */
class LaterTest {
    private val prefs = Preferences.userRoot().node("io/thernal/otto/test-later-${System.nanoTime()}")
    private val state = HomeState(prefs)

    @AfterTest
    fun forget() {
        prefs.removeNode()
    }

    @Test
    fun `a chat put off gives way to a new finish until that one is opened`() {
        val sessions = mapOf("old" to finished(at = 1L), "new" to finished(at = 2L))
        setLater(listOf(home(sessions).chat("old")), state)
        assertEquals("new", home(sessions).groups.single().top?.sessionId)
        state.markRead(lookKey(home(sessions).chat("new")))
        val top = home(sessions).groups.single().top
        assertEquals("old" to OtStateKind.Later, top?.sessionId to top?.state)
        assertEquals(OtStateKind.Seen, home(sessions).chat("new").state)
    }

    @Test
    fun `a chat said done waits again once it is put off, behind what is new`() {
        val sessions = mapOf("old" to finished(at = 3L), "new" to finished(at = 2L))
        sayDone(home(sessions).looks.filter { it.term?.sessionId == "old" }, state)
        assertEquals(listOf("new"), home(sessions).looks.map { it.term?.sessionId })
        assertTrue(setLater(listOf(home(sessions).chat("old")), state))
        assertEquals(listOf("new" to OtStateKind.Term, "old" to OtStateKind.Later), home(sessions).looks.map { it.term?.sessionId to it.kind })
        assertEquals(1, home(sessions).newLooks.size)
    }

    @Test
    fun `done ends it, and Undo brings it back as it was`() {
        val sessions = mapOf("one" to finished(at = 1L))
        setLater(listOf(home(sessions).chat("one")), state)
        sayDone(home(sessions).looks, state)
        assertEquals(emptyList(), home(sessions).looks)
        assertEquals(OtStateKind.Seen, home(sessions).chat("one").state)
        state.toast?.undo?.invoke()
        assertEquals(OtStateKind.Later, home(sessions).looks.single().kind)
    }

    @Test
    fun `a question put off leaves the questions, and a new one asks again`() {
        val asked = session(LiveState.Asks).copy(since = 1L)
        val put = home(mapOf("one" to asked)).also { assertEquals(1, it.asks.size) }
        setLater(put.asks, state)
        val later = home(mapOf("one" to asked))
        assertEquals(0, later.asks.size)
        assertFalse(later.looks.single().canBeDone)
        assertTrue(later.groups.single().isBusy)
        assertEquals(1, home(mapOf("one" to asked.copy(since = 2L))).asks.size)
    }

    @Test
    fun `an agent that goes on is no longer put off`() {
        setLater(listOf(home(mapOf("one" to finished(at = 1L))).chat("one")), state)
        assertEquals(OtStateKind.Work, home(mapOf("one" to session(LiveState.Working))).chat("one").state)
        assertFalse(home(mapOf("one" to session(LiveState.Working))).chat("one").canWait)
        assertEquals(OtStateKind.Done, home(mapOf("one" to finished(at = 2L))).chat("one").state)
    }

    @Test
    fun `a pending agent says what it waits on and waits for no look, one that asks at its prompt does`() {
        val done = finished(at = 1L).copy(status = AgentStatus.Done)
        val home = home(
            mapOf(
                "pending" to session(LiveState.Idle).copy(status = AgentStatus.Pending, about = "the CI run"),
                "asks" to done.copy(status = AgentStatus.Waiting, about = "which branch"),
                "opened" to session(LiveState.Idle).copy(status = AgentStatus.Idle),
                "done" to done,
            ),
        )
        val pending = home.chat("pending")
        assertEquals(Triple(OtStateKind.Pending, "the CI run", false), Triple(pending.state, pending.now, pending.canWait))
        assertEquals(listOf("asks" to "which branch"), home.asks.map { it.sessionId to it.now })
        assertEquals(OtStateKind.Idle, home.chat("opened").state)
        assertEquals(listOf("done"), home.looks.map { it.term?.sessionId })
    }

    @Test
    fun `a menu stands in one that asks, none in one that only says it waits`() {
        val home = home(
            mapOf(
                "asks" to session(LiveState.Asks),
                "permission" to session(LiveState.Permission),
                "says" to finished(at = 1L).copy(status = AgentStatus.Waiting),
            ),
        )
        assertEquals(listOf(true, true, false), listOf("asks", "permission", "says").map { home.chat(it).isAtMenu })
        assertEquals(OtStateKind.Ask, home.chat("says").state)
    }

    @Test
    fun `opening or putting off what is finished moves no project`() {
        val sessions = mapOf("a" to finished(at = 1L, hub = "A"), "b" to finished(at = 1L, hub = "B"), "c" to finished(at = 1L, hub = "C"))
        state.markRead(lookKey(home(sessions).chat("a")))
        setLater(listOf(home(sessions).chat("b")), state)
        assertEquals(listOf("A", "B", "C"), home(sessions).groups.map { it.name })
    }

    @Test
    fun `what was put off and opened is kept, however much there is of it`() {
        val keys = (1..300).map { "00000000-0000-0000-0000-000000000000@$it" }
        keys.forEach(state::markRead)
        state.markLater(keys, isLater = true)
        assertEquals(keys.toSet(), HomeState(prefs).read)
        assertEquals(keys.toSet(), HomeState(prefs).later)
        state.markLater(keys.drop(1), isLater = false)
        assertEquals(setOf(keys.first()), HomeState(prefs).later)
    }

    private fun home(sessions: Map<String, LiveSessionDto>): HomeData = Board(live = mapOf("mac" to sessions)).toHome(
        hereMacId = "mac",
        isConnected = true,
        nowMs = 10L,
        shells = emptyMap(),
        opened = emptyMap(),
        seen = state.seen,
        read = state.read,
        later = state.later,
    )

    private fun HomeData.chat(id: String): HomeTerm = checkNotNull(term("mac/$id"))

    private fun finished(at: Long, hub: String = "Otto") = session(LiveState.Idle, hub).copy(finishedAt = at)

    private fun session(state: LiveState, hub: String = "Otto") = LiveSessionDto(
        accountId = "a",
        alias = "me",
        project = hub,
        cwd = "~/$hub",
        state = state,
        repo = AgentRepoDto(hub = hub, name = "$hub · app", path = "~/$hub/app"),
        updatedAt = 1L,
    )
}
