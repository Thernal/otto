package io.thernal.otto.desktop.home

import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.core.protocol.AgentRepoDto
import io.thernal.otto.core.protocol.AgentTabDto
import io.thernal.otto.core.protocol.LiveSessionDto
import io.thernal.otto.core.protocol.LiveState
import io.thernal.otto.core.protocol.MacDto
import io.thernal.otto.desktop.board.Board
import java.io.File
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** Computers, their projects and a project's terminals, as the column and the page of a new agent take them. */
class HomeTreeTest {
    private val prefs = Preferences.userRoot().node("io/thernal/otto/test-tree-${System.nanoTime()}")
    private val state = HomeState(prefs)
    private val sent = mutableListOf<Map<String, String>>()
    private var answer: CommandResult = CommandResult.Done("""{"sessionId":"new"}""")
    private val controller = HomeController(CoroutineScope(Dispatchers.Unconfined), state) { name, args ->
        if (name == "agentStart") sent += args
        answer
    }

    @AfterTest
    fun forget() {
        prefs.removeNode()
    }

    @Test
    fun `the same project on two computers is two, this computer's first`() {
        val home = home(here = mapOf("a" to agent("Atlas", "app")), away = mapOf("b" to agent("Atlas", "app")))
        assertEquals(listOf("Work" to listOf("w/Atlas"), "Home" to listOf("h/Atlas")), home.devices.map { it.name to it.groups.map(HomeGroup::key) })
        assertEquals(listOf("w/a"), home.group("w/Atlas")?.terms?.map { it.key })
        assertEquals(null to "Home", home.term("w/a")?.computer to home.term("h/b")?.computer)
    }

    @Test
    fun `another computer is folded until it is opened`() {
        val home = home(here = mapOf("a" to agent("Atlas", "app")), away = mapOf("b" to agent("Otto", "app")))
        assertEquals(listOf("t:w/a"), rowsShown(home, state))
        state.toggleProject(deviceFold("h"), isActive = false)
        assertEquals(listOf("t:w/a", "t:h/b"), rowsShown(home, state))
    }

    @Test
    fun `a project holds the terminals of all its repos, each saying its own`() {
        val group = home(here = mapOf("a" to agent("Atlas", "server"), "b" to agent("Atlas", "design"))).groups.single()
        assertEquals(listOf("design", "server"), group.terms.map { it.repo })
        assertEquals(true, group.hasRepos)
    }

    @Test
    fun `an agent is where it works, wherever an older daemon put its tab`() {
        val moved = agent("Atlas", "server").copy(tab = AgentTabDto(group = AgentRepoDto("Otto", "Otto · app", "~/Otto/app")))
        assertEquals("Atlas", home(here = mapOf("a" to moved)).groups.single().project)
    }

    @Test
    fun `a folder the vault does not know is a project, its worktrees with it`() {
        val plain = agent("x", "x").copy(repo = null, cwd = "~/code/tool")
        val group = home(here = mapOf("a" to plain, "b" to plain.copy(cwd = "~/code/tool.worktrees/agent-1"))).groups.single()
        assertEquals(Triple("~/code/tool", "tool", 2), Triple(group.project, group.name, group.terms.size))
    }

    @Test
    fun `a project opened stays with no agent in it, and over a restart, until closed`() {
        state.openProject("Atlas", "~/Atlas/server")
        val again = HomeState(prefs)
        val group = home(opened = again.opened).groups.single()
        assertEquals(Triple("w/Atlas", "~/Atlas/server", 0), Triple(group.key, group.path, group.terms.size))
        again.closeProject("Atlas")
        assertEquals(emptyMap(), HomeState(prefs).opened.toMap())
    }

    @Test
    fun `a chosen folder is the project whose repo holds it, else itself`() {
        val user = System.getProperty("user.home")
        assertEquals("~/code/tool" to "~/code/tool", controller.projectOf(File("$user/code/tool")))
        assertEquals("/opt/tool" to "/opt/tool", controller.projectOf(File("/opt/tool")))
    }

    @Test
    fun `an agent opens where the shown terminal works, and is awaited`() {
        val home = home(here = mapOf("a" to agent("Atlas", "server"), "b" to agent("Atlas", "design")))
        openTerm(state, home.groups.single(), checkNotNull(home.term("w/a")))
        state.writeAgent(home.groups.single())
        state.draft = state.draft.copy(task = " Fix it\n\nSoon ")
        controller.startAgent(state.draft, "work")
        assertEquals(mapOf("macId" to "w", "path" to "~/Atlas/server", "account" to "work", "message" to "Fix it\n\nSoon"), sent.single())
        assertEquals("w/new" to "", state.awaited to state.draft.task)
    }

    @Test
    fun `what was written stays when the agent does not start`() {
        answer = CommandResult.Failed("no folder")
        state.draft = AgentDraft(task = "Fix it", macId = "w", project = "Atlas", path = "~/Atlas", isInWorktree = true)
        controller.startAgent(state.draft, null)
        assertEquals("worktree", sent.single()["where"])
        assertEquals(Triple("Fix it", false, "Not started: no folder"), Triple(state.draft.task, state.draft.isStarting, state.toast?.text))
        assertNull(state.awaited)
    }

    private fun home(
        here: Map<String, LiveSessionDto> = emptyMap(),
        away: Map<String, LiveSessionDto>? = null,
        opened: Map<String, String> = emptyMap(),
    ): HomeData = Board(
        macs = if (away == null) emptyMap() else mapOf("w" to mac("Work"), "h" to mac("Home")),
        live = mapOf("w" to here) + away?.let { mapOf("h" to it) }.orEmpty(),
    ).toHome(hereMacId = "w", isConnected = true, nowMs = 10L, shells = emptyMap(), opened = opened, seen = emptySet())

    private fun mac(name: String) = MacDto(name = name, startedAt = 1L, lastSeenAt = 10L)

    private fun agent(hub: String, repo: String) = LiveSessionDto(
        accountId = "a",
        alias = "work",
        project = hub,
        cwd = "~/$hub/$repo",
        state = LiveState.Idle,
        repo = AgentRepoDto(hub = hub, name = "$hub · $repo", path = "~/$hub/$repo"),
        updatedAt = 1L,
    )
}
