package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.subagents.DsSubagentsStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The head's subagents key: its fill and its spoken description follow what the subagents do. */
class DeskSubagentsKeyTest {
    private fun sub(name: String, state: DsState) = DeskPointFixtures.base.copy(name = name, state = state)

    @Test
    fun `an agent with no subagents has no key`() {
        assertNull(emptyList<DeskAgentItem>().toSubagentsKey())
    }

    @Test
    fun `one that waits makes it amber and is named`() {
        val key = listOf(
            sub("Strings", DsState.Done),
            sub("Deep link routes", DsState.Working),
            sub("Tablet layout", DsState.Needs),
        ).toSubagentsKey()!!
        assertEquals(DsSubagentsStatus.Waiting, key.status)
        assertEquals(1, key.waiting)
        assertEquals(3, key.count)
        assertEquals("3 subagents — Tablet layout asks you", key.description)
    }

    @Test
    fun `several that wait are counted, and a failed one is said so`() {
        val two = listOf(sub("A", DsState.Needs), sub("B", DsState.Failed), sub("C", DsState.Done)).toSubagentsKey()!!
        assertEquals(2, two.waiting)
        assertEquals("3 subagents — 2 need you", two.description)
        val failed = listOf(sub("B", DsState.Failed)).toSubagentsKey()!!
        assertEquals("1 subagent — B failed", failed.description)
    }

    @Test
    fun `working ones make it tonal, and the rest is counted`() {
        val key = listOf(sub("A", DsState.Working), sub("B", DsState.Queued), sub("C", DsState.Done)).toSubagentsKey()!!
        assertEquals(DsSubagentsStatus.Running, key.status)
        assertEquals(0, key.waiting)
        assertEquals("3 subagents — 2 running · 1 done", key.description)
    }

    @Test
    fun `done ones are quiet`() {
        val key = listOf(sub("A", DsState.Done), sub("B", DsState.Done), sub("C", DsState.Done)).toSubagentsKey()!!
        assertEquals(DsSubagentsStatus.Done, key.status)
        assertEquals("3 subagents — all done", key.description)
        assertEquals("2 subagents — 1 idle · 1 done", listOf(sub("A", DsState.Idle), sub("B", DsState.Done)).toSubagentsKey()?.description)
    }
}
