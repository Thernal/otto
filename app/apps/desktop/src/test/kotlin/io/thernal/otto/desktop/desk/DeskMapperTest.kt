package io.thernal.otto.desktop.desk

import io.thernal.otto.core.daemon.ChatRole
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.desktop.Row
import io.thernal.otto.desktop.board.BoardState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DeskMapperTest {
    private val now = DeskFixtures.now
    private val zone = DeskFixtures.timeZone
    private val dealt = DeskFixtures.state(DeskFixtures.dealt).toDesk(now, zone)
    private val clear = DeskFixtures.state(DeskFixtures.clear).toDesk(now, zone)

    @Test
    fun `what waits is the asks and the open cards and the tasks that wait`() {
        assertEquals(4, dealt.needsCount)
        assertEquals(0, clear.needsCount)
    }

    @Test
    fun `an answered or expired ask does not wait`() {
        val answered = DeskFixtures.dealt.asks.getValue("a1")
            .copy(answer = io.thernal.otto.core.protocol.AskAnswerDto(macId = "m1", optionId = "allow", answeredAt = 1))
        val expired = DeskFixtures.dealt.asks.getValue("a2").copy(expiresAt = 1)
        val board = DeskFixtures.dealt.copy(asks = mapOf("a1" to answered, "a2" to expired, "a3" to DeskFixtures.dealt.asks.getValue("a3")))
        assertEquals(2, DeskFixtures.state(board).toDesk(now, zone).needsCount)
    }

    @Test
    fun `a task that waits for the owner counts, and is the one whose question carries the keys`() {
        val waiting = DeskFixtures.dealt.tasks.getValue("dig").copy(state = io.thernal.otto.core.protocol.TaskState.Waiting, waitingOn = "Keep the old login flow?")
        val board = DeskFixtures.dealt.copy(tasks = DeskFixtures.dealt.tasks + ("dig" to waiting), asks = emptyMap(), actions = emptyMap())
        val desk = DeskFixtures.state(board).toDesk(now, zone)
        assertEquals(1, desk.needsCount)
        assertTrue("dig" in desk.waiting)
    }

    @Test
    fun `the Mac is online while the daemon answers and it was seen within 11 minutes`() {
        assertTrue(dealt.mac.isOnline)
        assertEquals("home-mac — online, seen 1m ago", dealt.mac.description)
        val stale = DeskFixtures.dealt.copy(macs = DeskFixtures.dealt.macs.mapValues { (_, mac) -> mac.copy(lastSeenAt = now.toEpochMilliseconds() - 14 * 60_000) })
        val offline = DeskFixtures.state(stale).toDesk(now, zone)
        assertFalse(offline.mac.isOnline)
        assertEquals("14m", offline.mac.age)
        assertTrue(offline.isStale)
        assertEquals(DsState.Offline, offline.otto.state)
    }

    @Test
    fun `an unreachable daemon is offline from when it was last heard`() {
        val lost = BoardState(board = DeskFixtures.dealt, isConnected = false, lostAt = now.toEpochMilliseconds() - 3 * 60_000)
            .toDesk(now, zone)
        assertFalse(lost.mac.isOnline)
        assertEquals("3m", lost.mac.age)
        assertFalse(lost.otto.canStop)
    }

    @Test
    fun `the latest yes or no question of each waiting task is offered its two answers`() {
        val asking = Row("9", ChatRole.Assistant, "Yalnız sifarişlər siyahısı. Bir buraxılış da v1-də saxlayaq?", "", 0, "auto")
        val chat = DeskFixtures.chat.take(2) + asking + Row("10", ChatRole.Assistant, "Inbox işi bitdi.", "", 0, "otto")
        val messages = chat.toMessages(setOf("auto", "otto"), zone)
        assertTrue(messages[2].isYesNo)
        assertFalse(messages.last().isYesNo)
        assertEquals("09:50", messages.first().time)
        assertEquals(DeskMessageKind.Owner, messages[1].kind)
    }

    @Test
    fun `only the latest question of a waiting task, and none of a task that does not wait, has the keys`() {
        val keyed = DeskFixtures.chat.toMessages(setOf("auto"), zone).filter { it.isYesNo }
        assertEquals(listOf("3"), keyed.map { it.id })
        assertFalse(DeskFixtures.chat.toMessages(emptySet(), zone).any { it.isYesNo })
        assertFalse("Which account should I use?".isYesNoQuestion())
        assertTrue("Davam edək?".isYesNoQuestion())
    }
}
