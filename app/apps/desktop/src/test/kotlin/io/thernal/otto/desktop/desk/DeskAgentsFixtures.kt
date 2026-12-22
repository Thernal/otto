package io.thernal.otto.desktop.desk

import io.thernal.otto.core.protocol.AgentRepoDto
import io.thernal.otto.core.protocol.ResourceSlotDto
import io.thernal.otto.core.protocol.ResourceHolderDto
import io.thernal.otto.core.protocol.QueuedStartDto
import io.thernal.otto.core.protocol.AgentLoadDto
import io.thernal.otto.core.protocol.LiveSessionDto
import io.thernal.otto.core.protocol.LiveState
import io.thernal.otto.core.protocol.LoadDto
import io.thernal.otto.core.protocol.LoadHolderDto
import io.thernal.otto.core.protocol.MacDto
import io.thernal.otto.core.protocol.MemoryDto
import io.thernal.otto.core.protocol.PointDto
import io.thernal.otto.desktop.board.Board
import io.thernal.otto.desktop.board.BoardState
import kotlin.time.Duration.Companion.minutes

/** Two repos on this computer — a parent with a child, two that need you — and one on a computer that is gone. */
object DeskAgentsFixtures {
    private val now = DeskFixtures.now.toEpochMilliseconds()

    private fun mac(name: String, seen: Long) = MacDto(
        name = name,
        aliases = mapOf("personal" to "acc-personal"),
        startedAt = 1,
        lastSeenAt = seen,
    )

    private fun agent(
        name: String,
        repo: String,
        state: LiveState,
        since: Int,
        parent: String? = null,
        command: String? = null,
    ) = LiveSessionDto(
        accountId = "acc-personal",
        alias = "personal",
        project = repo,
        cwd = "/Users/me/$repo",
        state = state,
        lastLine = "Working on $name",
        model = "claude-opus-4-1",
        context = 41,
        name = name,
        repo = AgentRepoDto(hub = repo, name = repo, path = "/Users/me/$repo"),
        branch = "feat/${name.lowercase().replace(' ', '-')}",
        worktree = "wt".takeIf { parent != null },
        parent = parent,
        since = now - since.minutes.inWholeMilliseconds,
        point = command?.let { PointDto(kind = "permission", command = it) },
        load = AgentLoadDto(points = 3, word = "heavy · Gradle tests", src = "reported", at = now),
        updatedAt = now,
    )

    val board = Board(
        macs = mapOf("m1" to mac("Studio", now), "m2" to mac("Tower", now - 60.minutes.inWholeMilliseconds)),
        live = mapOf(
            "m1" to mapOf(
                "a" to agent("Agent 10", "Otto app", LiveState.Working, since = 1),
                "b" to agent("Agent 2", "Otto app", LiveState.Asks, since = 5),
                "c" to agent("Routes", "Otto app", LiveState.Permission, since = 20, parent = "b", command = "git push"),
                "d" to agent("Registry", "Otto mac", LiveState.Idle, since = 3),
            ),
            "m2" to mapOf("e" to agent("Fidelity", "Atlas", LiveState.Stuck, since = 50)),
        ),
        loads = mapOf(
            "m1" to LoadDto(
                budget = 8,
                holders = listOf(LoadHolderDto("a", 3), LoadHolderDto("b", 2)),
                queue = listOf(QueuedStartDto(name = "Desktop routes", parentName = "Routes", wait = "budget", at = 5)),
                memory = MemoryDto(usedGb = 21.4, totalGb = 32.0, freePct = 33, pressure = "normal", swapGb = 0.0),
                slot = ResourceSlotDto(holder = ResourceHolderDto(label = "Tests"), since = now),
            ),
        ),
        limits = DeskFixtures.chats.limits,
    )

    val state = BoardState(board = board, isConnected = true, macId = "m1")

    val desk: DeskState = state.toDesk(DeskFixtures.now, DeskFixtures.timeZone)
}
