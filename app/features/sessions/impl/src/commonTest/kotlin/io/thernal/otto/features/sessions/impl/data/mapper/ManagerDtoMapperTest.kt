package io.thernal.otto.features.sessions.impl.data.mapper

import io.thernal.otto.core.protocol.ArchiveDto
import io.thernal.otto.core.protocol.ArchiveSearchDto
import io.thernal.otto.core.protocol.EventDto
import io.thernal.otto.core.protocol.HubsListDto
import io.thernal.otto.core.protocol.LiveSessionDto
import io.thernal.otto.core.protocol.LoadDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.core.protocol.ScreenDto
import io.thernal.otto.features.sessions.api.domain.model.AgentChoice
import io.thernal.otto.features.sessions.api.domain.model.AgentHub
import io.thernal.otto.features.sessions.api.domain.model.AgentLoad
import io.thernal.otto.features.sessions.api.domain.model.AgentLoadSource
import io.thernal.otto.features.sessions.api.domain.model.AgentOrigin
import io.thernal.otto.features.sessions.api.domain.model.AgentPoint
import io.thernal.otto.features.sessions.api.domain.model.AgentPointKind
import io.thernal.otto.features.sessions.api.domain.model.AgentRepo
import io.thernal.otto.features.sessions.api.domain.model.AgentScreen
import io.thernal.otto.features.sessions.api.domain.model.ArchivedAgent
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.LoadHolder
import io.thernal.otto.features.sessions.api.domain.model.MachineDisk
import io.thernal.otto.features.sessions.api.domain.model.MachineEvent
import io.thernal.otto.features.sessions.api.domain.model.MachineMemory
import io.thernal.otto.features.sessions.api.domain.model.MemoryPressure
import io.thernal.otto.features.sessions.api.domain.model.QueueWait
import io.thernal.otto.features.sessions.api.domain.model.QueuedStart
import io.thernal.otto.features.sessions.api.domain.model.ResourceHolder
import io.thernal.otto.features.sessions.api.domain.model.ResourceSlot
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ManagerDtoMapperTest {
    private val repo = AgentRepo(hub = "Otto", name = "Otto · app", path = "~/otto")

    @Test
    fun `an agent's registry fields map`() {
        val agent = live(
            """"state":"working","name":"Taps","repo":$REPO,"branch":"feat/taps","worktree":"~/otto.worktrees/taps",
            "parent":"s0","origin":"otto","since":5""",
        )

        assertEquals("Taps", agent.name)
        assertEquals(repo, agent.repo)
        assertEquals("feat/taps", agent.branch)
        assertEquals("~/otto.worktrees/taps", agent.worktree)
        assertEquals("s0", agent.parentId)
        assertEquals(AgentOrigin.Otto, agent.origin)
        assertEquals(5L, agent.since)
    }

    @Test
    fun `each origin maps and an unknown one is left out`() {
        val origins = listOf("otto", "app", "terminal", "cron").map { origin ->
            live(""""state":"idle","origin":"$origin"""").origin
        }

        assertEquals(listOf(AgentOrigin.Otto, AgentOrigin.App, AgentOrigin.Terminal, null), origins)
    }

    @Test
    fun `the status says what a session shows, and what needs the owner by what it asks for comes before it`() {
        val shown = listOf(
            """"state":"idle","status":"idle"""",
            """"state":"working","status":"working"""",
            """"state":"idle","status":"waiting"""",
            """"state":"working","status":"pending"""",
            """"state":"idle","status":"done"""",
            """"state":"permission","status":"waiting"""",
            """"state":"idle","status":"resting"""",
        ).map { fields -> live(fields).state }

        assertEquals(
            listOf(
                SessionState.Idle,
                SessionState.Working,
                SessionState.Asks,
                SessionState.Pending,
                SessionState.Done,
                SessionState.Permission,
                SessionState.Idle,
            ),
            shown,
        )
    }

    @Test
    fun `one that says it waits is at its prompt, one that asks is at a menu`() {
        val says = live(""""state":"idle","status":"waiting"""")
        assertEquals(SessionState.Asks, says.state)
        assertEquals(false, says.isAtMenu)
        assertEquals(true, live(""""state":"asks","status":"waiting"""").isAtMenu)
        assertEquals(true, live(""""state":"permission"""").isAtMenu)
    }

    @Test
    fun `a tab's title goes before the session's own, and an older daemon's group is not read`() {
        val agent = live(
            """"state":"idle","name":"Taps","repo":$REPO,
            "tab":{"name":"Login","group":{"hub":"Atlas","name":"Atlas · server","path":"~/atlas"}}""",
        )

        assertEquals("Login" to repo, agent.name to agent.repo)
    }

    @Test
    fun `a pending session says what it waits on, and that its turn is over`() {
        val between = live(""""state":"idle","status":"pending","about":"the CI run","background":true""")
        val inTurn = live(""""state":"working","status":"pending"""")

        assertEquals("the CI run" to true, between.about to between.isInBackground)
        assertEquals(null to false, inTurn.about to inTurn.isInBackground)
    }

    @Test
    fun `a daemon that writes no status is read by its state`() {
        val states = listOf(
            """"state":"idle","background":true""",
            """"state":"idle","finishedAt":5""",
            """"state":"idle"""",
        ).map { fields -> live(fields).state }

        assertEquals(listOf(SessionState.Pending, SessionState.Done, SessionState.Idle), states)
    }

    @Test
    fun `each state maps waiting reads as asks and an unknown one as idle`() {
        val wire = listOf("working", "waiting", "asks", "permission", "stuck", "idle", "done", "failed", "paused")

        val states = wire.map { state -> live(""""state":"$state"""").state }

        assertEquals(
            listOf(
                SessionState.Working,
                SessionState.Asks,
                SessionState.Asks,
                SessionState.Permission,
                SessionState.Stuck,
                SessionState.Idle,
                SessionState.Done,
                SessionState.Failed,
                SessionState.Idle,
            ),
            states,
        )
    }

    @Test
    fun `a point maps with its choices and keys`() {
        val point = live(
            """"state":"stuck","point":{"kind":"screen","askId":"a1","command":"make","excerpt":"menu",
            "choices":[{"label":"Use it","sub":"once","pick":true,"keys":["Down","Enter"]},{"label":"No"}],
            "escKeys":["Escape"]}""",
        ).point

        assertEquals(
            AgentPoint(
                kind = AgentPointKind.Screen,
                askId = "a1",
                command = "make",
                excerpt = "menu",
                choices = listOf(
                    AgentChoice(label = "Use it", sub = "once", isPick = true, keys = listOf("Down", "Enter")),
                    AgentChoice(label = "No", sub = null, isPick = false, keys = emptyList()),
                ),
                escKeys = listOf("Escape"),
            ),
            point,
        )
    }

    @Test
    fun `each point kind maps and an unknown one is left out`() {
        val kinds = listOf("ask", "permission", "screen", "failure", "form").map { kind ->
            live(""""state":"asks","point":{"kind":"$kind"}""").point?.kind
        }

        assertEquals(AgentPointKind.entries + null, kinds)
    }

    @Test
    fun `an agent's load maps an unknown source as estimated`() {
        val loads = listOf("reported", "estimated", "guessed").map { source ->
            live(""""state":"working","load":{"points":3,"word":"Gradle","src":"$source","at":7}""").load
        }

        assertEquals(
            listOf(AgentLoadSource.Reported, AgentLoadSource.Estimated, AgentLoadSource.Estimated)
                .map { source -> AgentLoad(points = 3, word = "Gradle", source = source, at = 7L) },
            loads,
        )
    }

    @Test
    fun `a session from a daemon before the manager maps without the new fields`() {
        val agent = live(""""state":"waiting"""")

        assertEquals(
            LiveSession(
                macId = "m",
                id = "s",
                accountId = "a",
                alias = "personal",
                project = "Otto",
                cwd = "~/otto",
                state = SessionState.Asks,
                title = null,
                lastLine = null,
                model = null,
                context = null,
                isInTmux = false,
                updatedAt = 1L,
            ),
            agent,
        )
    }

    @Test
    fun `a computer's load maps every field`() {
        val load = decode<LoadDto>(
            """{"budget":8,"used":6,"holders":[{"sessionId":"s1","points":3}],
            "queue":[{"name":"Routes","model":"sonnet","repo":"Otto · app","for":"Taps","wait":"budget","at":5}],
            "memory":{"usedGb":21.4,"totalGb":32,"freePct":33,"pressure":"warn","swapGb":1.5},
            "disk":{"usedGb":428.1,"totalGb":494.3,"freePct":13},"cpu":41,
            "slot":{"holder":{"label":"Otto CMP"},"since":2,"waiting":1},"updatedAt":9}""",
        ).toMachineLoad(macId = "m")

        assertEquals("m", load.macId)
        assertEquals(8, load.budget)
        assertEquals(6, load.used)
        assertEquals(41, load.cpuPct)
        assertEquals(MachineDisk(usedGb = 428.1, totalGb = 494.3), load.disk)
        assertEquals(listOf(LoadHolder(sessionId = "s1", points = 3)), load.holders)
        assertEquals(
            listOf(
                QueuedStart(
                    name = "Routes",
                    model = "sonnet",
                    repo = "Otto · app",
                    parentName = "Taps",
                    wait = QueueWait.Budget,
                    startsAt = 5,
                ),
            ),
            load.queue,
        )
        assertEquals(
            MachineMemory(usedGb = 21.4, totalGb = 32.0, freePct = 33, pressure = MemoryPressure.Warn, swapGb = 1.5),
            load.memory,
        )
        assertEquals(
            ResourceSlot(holder = ResourceHolder(taskId = null, label = "Otto CMP"), since = 2L, waiting = 1),
            load.buildSlot,
        )
        assertEquals(9L, load.updatedAt)
    }

    @Test
    fun `each wait and pressure maps and an unknown one is left out`() {
        val load = decode<LoadDto>(
            """{"queue":[{"name":"a","wait":"account"},{"name":"b","wait":"memory"},{"name":"c","wait":"moon"}]}""",
        ).toMachineLoad(macId = "m")
        val pressures = listOf("normal", "critical", "odd").map { pressure ->
            decode<LoadDto>(
                """{"memory":{"usedGb":1,"totalGb":2,"freePct":50,"pressure":"$pressure","swapGb":0}}""",
            ).toMachineLoad(macId = "m").memory?.pressure
        }

        assertEquals(listOf(QueueWait.Account, QueueWait.Memory, null), load.queue.map { start -> start.wait })
        assertEquals(listOf(MemoryPressure.Normal, MemoryPressure.Critical, null), pressures)
    }

    @Test
    fun `an empty load maps to nothing held`() {
        val load = decode<LoadDto>("{}").toMachineLoad(macId = "m")

        assertEquals(emptyList(), load.holders)
        assertEquals(emptyList(), load.queue)
        assertNull(load.memory)
        assertEquals(ResourceSlot(holder = null, since = null, waiting = 0), load.buildSlot)
    }

    @Test
    fun `an archived agent maps every field`() {
        val agent = decode<ArchiveDto>("{$ARCHIVE}").toArchivedAgent(macId = "m", sessionId = "s")

        assertEquals(archived(hit = null), agent)
    }

    @Test
    fun `a search result maps with what it matched`() {
        val results = decode<ArchiveSearchDto>("""{"results":[{"sessionId":"s","hit":"route",$ARCHIVE}]}""").results

        assertEquals(listOf(archived(hit = "route")), results.map { result -> result.toArchivedAgent(macId = "m") })
    }

    @Test
    fun `a ready event maps and another kind is ignored`() {
        val events = listOf("ready", "alarm").map { kind ->
            decode<EventDto>("""{"kind":"$kind","text":"Opened","route":"otto://otto","at":3}""")
                .toMachineEvent(macId = "m")
        }

        assertEquals(listOf(MachineEvent(macId = "m", text = "Opened", route = "otto://otto", at = 3L), null), events)
    }

    @Test
    fun `a screen maps`() {
        val screen = decode<ScreenDto>("""{"text":"menu","cols":48,"rows":30,"at":4}""")
            .toAgentScreen(macId = "m", sessionId = "s")

        assertEquals(AgentScreen(macId = "m", sessionId = "s", text = "menu", cols = 48, rows = 30, at = 4L), screen)
    }

    @Test
    fun `a hub's repo maps and is present unless it says otherwise`() {
        val repos = decode<HubsListDto>(
            """{"repos":[{"hub":"Otto","name":"Otto · app","path":"~/otto","account":"personal"},
            {"hub":"Recipes","name":"Recipes","path":"~/recipes","remote":"git@host:recipes.git","present":false}]}""",
        ).repos.map { repo -> repo.toAgentHub() }

        assertEquals(
            listOf(
                AgentHub("Otto", "Otto · app", "~/otto", remote = null, isPresent = true, account = "personal"),
                AgentHub("Recipes", "Recipes", "~/recipes", "git@host:recipes.git", isPresent = false, account = null),
            ),
            repos,
        )
    }

    private fun archived(hit: String?): ArchivedAgent {
        return ArchivedAgent(
            macId = "m",
            sessionId = "s",
            name = "Push routes",
            repo = repo,
            branch = "feat/push",
            model = "Sonnet",
            openedAt = 1L,
            closedAt = 4L,
            tookMillis = 3L,
            state = SessionState.Done,
            result = "Routes",
            checked = "tests",
            hit = hit,
        )
    }

    private fun live(fields: String): LiveSession {
        return decode<LiveSessionDto>(
            """{"accountId":"a","alias":"personal","project":"Otto","cwd":"~/otto","updatedAt":1,$fields}""",
        ).toLiveSession(macId = "m", id = "s")
    }

    private inline fun <reified T> decode(json: String): T {
        return ProtocolJson.decodeFromString(json)
    }

    private companion object {
        const val REPO = """{"hub":"Otto","name":"Otto · app","path":"~/otto"}"""
        const val ARCHIVE = """"name":"Push routes","repo":$REPO,"branch":"feat/push","model":"Sonnet",
            "opened":1,"closed":4,"took":3,"state":"done","result":"Routes","checked":"tests" """
    }
}
