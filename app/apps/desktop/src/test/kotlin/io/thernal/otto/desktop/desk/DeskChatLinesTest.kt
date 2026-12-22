package io.thernal.otto.desktop.desk

import io.thernal.otto.core.daemon.ChatRole
import io.thernal.otto.desktop.Row
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.TimeZone

class DeskChatLinesTest {
    private val worker = "Worker 222ad208 in Otto App (222ad208-1da6-4eaf-917b-21d27e9bd452)"
    private val rows = listOf(
        Row(id = "1", role = ChatRole.Owner, text = "Is the build out?", note = "", at = 1),
        Row(id = "2", role = ChatRole.Event, text = "$worker finished its turn: working\nverified: not said", note = "", at = 2, taskId = "t1"),
        Row(id = "3", role = ChatRole.Event, text = "$worker finished its turn: done\n- Sent 0.1.0 (24)\nverified: make test", note = "", at = 3, taskId = "t1"),
        Row(id = "4", role = ChatRole.Event, text = "$worker ended.", note = "", at = 4, taskId = "t1"),
        Row(id = "5", role = ChatRole.Assistant, text = "Yes, 0.1.0 (24) is out.", note = "", at = 5),
        Row(id = "6", role = ChatRole.Event, text = "Otto's session was renewed.", note = "", at = 6),
    )
    private val lines = rows.toMessages(waiting = emptySet(), timeZone = TimeZone.UTC)

    @Test
    fun `no line shows the daemon's worker head and a turn with nothing to say is gone`() {
        assertEquals(listOf("1", "4", "5", "6"), lines.map { it.id })
        assertTrue(lines.none { "finished its turn" in it.text || "222ad208" in it.text })
    }

    @Test
    fun `a worker's report is no line and a moment a line of its own`() {
        assertTrue(lines.none { it.id == "3" })
        assertEquals(DeskMessageKind.Event, lines.first { it.id == "4" }.kind)
        assertEquals("Worker ended.", lines.first { it.id == "4" }.text)
    }

    @Test
    fun `Otto's chat holds the owner's and Otto's words and the daemon's own`() {
        assertEquals(listOf("1", "5", "6"), lines.forOtto().map { it.id })
    }
}
