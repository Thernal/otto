package io.thernal.otto.desktop.desk

import io.thernal.otto.core.protocol.AskAnswerDto
import io.thernal.otto.core.protocol.AskDto
import io.thernal.otto.core.protocol.AskKind
import io.thernal.otto.core.protocol.TaskDto
import io.thernal.otto.core.protocol.TaskState
import io.thernal.otto.desktop.board.Board
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class DeskNeedsTest {
    private val now = Instant.fromEpochMilliseconds(1_793_000_000_000)

    @Test
    fun `what waits is the open asks and the tasks that wait`() {
        val answered = ask().copy(answer = AskAnswerDto(macId = "m", optionId = "allow", answeredAt = 1))
        val lapsed = ask().copy(expiresAt = now.toEpochMilliseconds())
        val board = Board(
            asks = mapOf("open" to ask(), "answered" to answered, "lapsed" to lapsed),
            tasks = mapOf("waits" to task(TaskState.Waiting), "works" to task(TaskState.Running)),
        )
        assertEquals(2, board.needsCount(now))
        assertEquals(0, Board().needsCount(now))
    }

    private fun ask() = AskDto(
        kind = AskKind.Permission,
        macId = "m",
        mac = "Home",
        sessionId = "s",
        accountId = "a",
        alias = "work",
        project = "Otto",
        title = "Run a command",
        text = "ls",
        createdAt = 1L,
        expiresAt = now.toEpochMilliseconds() + 1,
    )

    private fun task(state: TaskState) = TaskDto(title = "Dig", state = state, workers = emptyMap(), createdAt = 1L, updatedAt = 1L)
}
