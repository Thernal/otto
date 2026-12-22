package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.state.DsAgentState
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.protocol.AGREEMENT_HEAVY_BUILDS
import io.thernal.otto.core.protocol.AGREEMENT_OWN
import io.thernal.otto.core.protocol.AGREEMENT_PHONE_TESTS
import io.thernal.otto.core.protocol.AgreementDto
import io.thernal.otto.core.protocol.AgentStatus
import io.thernal.otto.core.protocol.LiveState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DeskAgentsMapperTest {
    private val agents = DeskAgentsFixtures.desk.agents

    @Test
    fun `the latest at work comes first, a folder by its latest agent, and a child under its parent`() {
        // At work: Agent 10; Registry stopped 3 minutes ago, Fidelity 50.
        assertEquals(listOf("Otto app", "Otto mac", "Atlas"), agents.folders.map { it.name })
        val app = agents.folders.first()
        assertEquals(listOf("Agent 10", "Agent 2"), app.agents.map { it.name })
        val parent = app.agents.single { it.name == "Agent 2" }
        assertEquals(listOf("Routes"), parent.children.map { it.name })
        assertEquals("~/Otto app", app.path)
        assertEquals("Studio", app.computer)
        assertEquals("Opus", parent.model)
        assertEquals("git push", parent.children.first().line)
    }

    @Test
    fun `what needs you goes oldest first and a computer that is gone is left out and said`() {
        assertEquals(listOf("c", "b"), agents.needs.map { it.sessionId })
        assertEquals(listOf(true), agents.folders.filter { it.isOffline }.map { it.name == "Atlas" })
        assertEquals(listOf("Tower is not reachable since 09:05"), agents.offline)
    }

    @Test
    fun `an agent that starts work comes first and brings its folder up, the rest keep their order`() {
        val board = DeskAgentsFixtures.board
        val m1 = board.live.getValue("m1")
        val now = DeskFixtures.now.toEpochMilliseconds()
        val started = board.copy(
            live = board.live + ("m1" to m1 + ("d" to m1.getValue("d").copy(state = LiveState.Working, since = now))),
        )
        val after = DeskAgentsFixtures.state.copy(board = started)
            .toDesk(DeskFixtures.now, DeskFixtures.timeZone).agents
        assertEquals(listOf("Otto mac", "Otto app", "Atlas"), after.folders.map { it.name })
        assertEquals(listOf("Agent 10", "Agent 2"), after.folders[1].agents.map { it.name })
        // Those that stop keep to when they stopped: Agent 10, the last to stop, stays first.
        val failed = board.copy(
            live = board.live + ("m1" to m1.mapValues { it.value.copy(state = LiveState.Failed) }),
        )
        val stopped = DeskAgentsFixtures.state.copy(board = failed)
            .toDesk(DeskFixtures.now, DeskFixtures.timeZone).agents
        assertEquals(agents.all.map { it.ref }, stopped.all.map { it.ref })
        assertEquals(DsState.Failed, stopped.all.first().state)
    }

    @Test
    fun `the load sums the budget, names the holders and says the memory in use`() {
        val load = agents.load
        assertEquals(5, load.used)
        assertEquals(8, load.budget)
        assertEquals(listOf("Agent 10", "Agent 2"), load.holders.map { it.name })
        assertEquals(67, load.memoryUsed)
        assertEquals(listOf("personal"), load.accounts.map { it.alias })
        assertEquals("Otto app · Gradle tests", load.holders.first().detail)
        assertEquals(true, load.holders.first().isReported)
        assertEquals(2, load.idle)
        assertEquals(listOf("for Routes · at ≤ 5"), load.queue.map { it.detail })
        assertEquals("21.4 of 32 GB", load.memories.single().size)
        assertEquals("Studio", load.computers)
        assertNull(DeskAgents().load.budget)
        assertEquals("—", DeskAgents().load.words())
    }

    private fun altered(change: (Map<String, io.thernal.otto.core.protocol.LiveSessionDto>) ->
        Map<String, io.thernal.otto.core.protocol.LiveSessionDto>): DeskAgents {
        val board = DeskAgentsFixtures.board
        val changed = board.copy(live = board.live + ("m1" to change(board.live.getValue("m1"))))
        return DeskAgentsFixtures.state.copy(board = changed).toDesk(DeskFixtures.now, DeskFixtures.timeZone).agents
    }

    @Test
    fun `the computers are tabs, those that report first, each with what waits on it`() {
        assertEquals(listOf("Studio", "Tower"), agents.tabs.map { it.name })
        assertEquals(listOf(true, false), agents.tabs.map { it.isOnline })
        assertEquals("m1", agents.tabOf(null)?.id)
        assertEquals("m2", agents.tabOf("m2")?.id)
        assertEquals("m1", agents.tabOf("gone")?.id)
        // Agent 2 asks and its subagent Routes waits for permission: both count; Tower is gone, so nothing counts there.
        assertEquals(2, agents.waitingOn("m1"))
        assertEquals(0, agents.waitingOn("m2"))
        assertEquals(listOf("Otto app", "Otto mac"), agents.foldersOn(agents.tabOf("m1")).map { it.name })
        assertEquals(listOf("Atlas"), agents.foldersOn(agents.tabOf("m2")).map { it.name })
        assertEquals("Offline since 09:05", agents.tabOf("m2")?.offlineSince?.let { "Offline since $it" })
        assertNull(agents.tabOf("m1")?.offlineSince)
    }

    @Test
    fun `the load of a computer is its own, with its holders as segments`() {
        val studio = agents.tabOf("m1")
        assertEquals(8, studio?.budget)
        assertEquals(listOf(3, 2), studio?.segments?.map { it.points })
        assertEquals(emptyList(), agents.tabOf("m2")?.segments)
    }

    @Test
    fun `each computer that says its budget has its own load, and Load falls back to the first`() {
        assertEquals(listOf("m1"), agents.loads.map { it.macId })
        assertEquals("Studio", agents.loadOf("m2").computers)
        assertEquals(8, agents.loadOf(null).budget)
    }

    @Test
    fun `the agreements name their computers, the repo's own, or nothing agreed`() {
        val agreed = DeskAgentsFixtures.state.copy(
            board = DeskAgentsFixtures.board.copy(
                agreements = mapOf(
                    AGREEMENT_PHONE_TESTS to AgreementDto(on = "m2", by = "m1", at = 0),
                    AGREEMENT_HEAVY_BUILDS to AgreementDto(on = AGREEMENT_OWN, by = "m1", at = 0),
                ),
            ),
        ).toDeskAgreements()
        assertEquals(DeskAgreement(on = "m2", name = "Tower"), agreed.phoneTests)
        assertEquals(REPOS_OWN, agreed.heavyBuilds.name)
        assertEquals(listOf("Studio", "Tower"), agreed.computers.map { it.name })
        assertEquals(DeskAgreement(), DeskAgentsFixtures.state.toDeskAgreements().phoneTests)
    }

    @Test
    fun `a subagent is not listed but is known by its ref, its parent and its root`() {
        assertEquals(listOf("Agent 10", "Agent 2", "Registry", "Fidelity"), agents.listed.map { it.name })
        val routes = DeskAgentRef("m1", "c")
        val parent = DeskAgentRef("m1", "b")
        assertEquals("Routes", agents.agent(routes)?.name)
        assertEquals(parent, agents.agent(routes)?.parent)
        assertEquals("Agent 2", agents.parentOf(routes)?.name)
        assertEquals(listOf("Routes"), agents.subagentsOf(parent).map { it.name })
        assertEquals(emptyList(), agents.subagentsOf(routes))
        assertEquals(parent, agents.rootOf(routes))
        assertEquals(parent, agents.rootOf(parent))
        assertNull(agents.agent(parent)?.parent)
    }

    @Test
    fun `an agent that waits shows its own tag and lifts none`() {
        val agent = agents.agent(DeskAgentRef("m1", "b"))!!
        assertEquals("Question", agent.tag)
        assertEquals(DsState.Needs, agent.tagState)
        assertNull(agent.liftedTag)
        assertNull(agent.liftedNote)
        assertEquals("Permission", agents.agent(DeskAgentRef("m1", "c"))?.tag)
        assertEquals("Stuck", agents.agent(DeskAgentRef("m2", "e"))?.tag)
        assertNull(agents.agent(DeskAgentRef("m1", "a"))?.tag)
    }

    @Test
    fun `an agent that waits for nothing lifts the tag of its waiting subagent and says whose`() {
        val lifted = altered { live -> live + ("b" to live.getValue("b").copy(state = LiveState.Working)) }
        val parent = lifted.agent(DeskAgentRef("m1", "b"))!!
        assertNull(parent.tag)
        assertEquals("Permission", parent.liftedTag)
        assertEquals(DsState.Needs, parent.liftedState)
        assertEquals("from its subagent Routes", parent.liftedNote)
        // The bar and the tab count the lifted need all the same.
        assertEquals(listOf("c"), lifted.needs.map { it.sessionId })
        assertEquals(1, lifted.waitingOn("m1"))
    }

    @Test
    fun `two waiting subagents are counted, and the oldest gives the tag`() {
        val routes = DeskAgentsFixtures.board.live.getValue("m1").getValue("c")
        val lifted = altered { live ->
            live + ("b" to live.getValue("b").copy(state = LiveState.Idle)) +
                ("f" to routes.copy(name = "Extra", state = LiveState.Stuck, since = routes.since!! + 1))
        }
        val parent = lifted.agent(DeskAgentRef("m1", "b"))!!
        assertEquals("Permission", parent.liftedTag)
        assertEquals("from 2 of its subagents", parent.liftedNote)
        assertEquals(listOf("Extra", "Routes"), lifted.subagentsOf(parent.ref).map { it.name }.sorted())
        assertEquals(listOf("Question", "Permission"), listOf(agents.agent(parent.ref)?.tag, agents.agent(DeskAgentRef("m1", "c"))?.tag))
    }

    @Test
    fun `an agent that waits on something is pending, and a finished one is green until looked at`() {
        val board = DeskAgentsFixtures.board
        val m1 = board.live.getValue("m1")
        val now = DeskFixtures.now.toEpochMilliseconds()
        val changed = board.copy(
            live = board.live + (
                "m1" to m1 + mapOf(
                    "a" to m1.getValue("a").copy(state = LiveState.Idle, status = AgentStatus.Pending, about = "the CI run"),
                    "d" to m1.getValue("d").copy(finishedAt = now - 1),
                )
            ),
        )
        val after = DeskAgentsFixtures.state.copy(board = changed).toDesk(DeskFixtures.now, DeskFixtures.timeZone).agents
        val pending = after.agent(DeskAgentRef("m1", "a"))
        assertEquals(Triple(DsState.Pending, DsAgentState.Pending, "Pending"), pending?.let {
            Triple(it.state, it.agentState, it.stateWord)
        })
        assertEquals("the CI run" to false, pending?.line to pending?.isInTurn)

        val unseen = after.marked(seen = emptyMap())
        val finished = unseen.agent(DeskAgentRef("m1", "d"))
        assertEquals(Triple(DsState.Finished, DsAgentState.Finished, "Finished"), finished?.let {
            Triple(it.state, it.agentState, it.stateWord)
        })
        assertEquals(DsState.Finished, unseen.folders.single { it.name == "Otto mac" }.state)

        val seen = after.marked(seen = mapOf("m1|d" to now - 1))
        assertEquals(DsState.Done, seen.agent(DeskAgentRef("m1", "d"))?.state)
    }
}
