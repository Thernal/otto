package io.thernal.otto.desktop.home

import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.core.daemon.TabOrder
import io.thernal.otto.core.protocol.AgentRepoDto
import io.thernal.otto.core.protocol.AgentTabDto
import io.thernal.otto.core.protocol.LiveSessionDto
import io.thernal.otto.core.protocol.LiveState
import io.thernal.otto.desktop.FakeDaemon
import io.thernal.otto.desktop.board.Board
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking

/** A tab's title and group as the daemon keeps them, and what an agent asks of a tab. */
class WindowTabsTest {
    private val prefs = Preferences.userRoot().node("io/thernal/otto/test-tabs-${System.nanoTime()}")
    private val state = HomeState(prefs)
    private val terminals = TermHost(colors = { error("nothing is drawn") }, onEnd = {}, canStart = false)
    private val sent = mutableListOf<Pair<String, Map<String, String>>>()
    private var answer: CommandResult = CommandResult.Done("Login")
    private val controller = HomeController(CoroutineScope(Dispatchers.Unconfined), state) { name, args ->
        if (name == "agentRename") sent += name to args
        answer
    }

    @AfterTest
    fun forget() {
        prefs.removeNode()
    }

    @Test
    fun `a name this window held goes to the daemon once, and is let go once the agent shows it`() {
        state.rename(KEY, "Login")
        val before = home(session()).terms()
        repeat(2) { controller.handNames(before) }
        assertEquals("agentRename" to mapOf("macId" to "mac", "sessionId" to "one", "name" to "Login"), sent.single())
        assertEquals("Login", home(session()).terms().single().title, "shown meanwhile")
        controller.handNames(home(session().copy(tab = AgentTabDto(name = "Login"))).terms())
        assertTrue(state.names.isEmpty())
        assertEquals("Theirs", home(session().copy(tab = AgentTabDto(name = "Theirs"))).terms().single().title)
    }

    @Test
    fun `a name the daemon does not take stays this window's`() {
        answer = CommandResult.Failed("unknown command agentRename")
        state.rename(KEY, "Login")
        repeat(2) { controller.handNames(home(session()).terms()) }
        assertEquals(1, sent.size)
        assertEquals("Login", home(session()).terms().single().title)
    }

    @Test
    fun `an empty name asks the daemon for the tab's own`() {
        state.onOwnName = {}
        HomeController(CoroutineScope(Dispatchers.Unconfined), state) { name, args ->
            sent += name to args
            CommandResult.Failed("away")
        }.start()
        sent.clear()
        state.rename(KEY, "")
        assertEquals(mapOf("macId" to "mac", "sessionId" to "one", "name" to ""), sent.single { it.first == "agentRename" }.second)
        assertEquals("Not renamed: away", state.toast?.text)
    }

    @Test
    fun `a tab put in another group is shown there and does not make it busy`() {
        val moved = session().copy(state = LiveState.Working, tab = AgentTabDto(group = AgentRepoDto("Atlas", "Atlas · server", "~/Atlas/server")))
        val group = home(moved).groups.single()
        assertEquals(Triple("Atlas", "server", "~/Atlas/server"), Triple(group.project, group.name, group.path))
        assertEquals(false, group.isBusy)
        assertEquals(true, home(session().copy(state = LiveState.Working)).groups.single().isBusy)
    }

    @Test
    fun `an agent brings a tab to the front and closes it, and hears why not`() {
        var fronts = 0
        val take = { action: TabOrder.Action, id: String ->
            takeOrder(TabOrder(1, action, "mac", id), home(session()), state, terminals) { fronts++ }
        }
        assertNull(take(TabOrder.Action.Focus, "one"))
        assertEquals(Triple(HomePage.Group("Otto/app"), "mac/one", 1), Triple(state.page, state.tabOf["Otto/app"], fronts))
        assertNull(take(TabOrder.Action.Close, "one"))
        assertEquals(setOf("mac/one"), state.hidden)
        assertEquals("its tab is closed already", take(TabOrder.Action.Close, "one"))
        assertNull(take(TabOrder.Action.Focus, "one"))
        assertTrue(state.hidden.isEmpty(), "in front, it is open again")
        assertEquals("it has no tab in the window", take(TabOrder.Action.Focus, "gone"))
    }

    @Test
    fun `the daemon's orders are read and answered`() = runBlocking {
        val fake = FakeDaemon { line ->
            if ("\"window\"" in line) {
                listOf(
                    """{"reply":"tab","id":7,"action":"focus","macId":"mac","sessionId":"one"}""",
                    """{"reply":"tab","id":8,"action":"spin","macId":"mac","sessionId":"one"}""",
                )
            } else {
                listOf("""{"reply":"done","message":"heard"}""")
            }
        }
        assertEquals(listOf(TabOrder(7, TabOrder.Action.Focus, "mac", "one")), fake.daemon().windowOrders().toList())
        fake.daemon().tabDone(7, "no")
        assertEquals("""{"op":"tabDone","id":7,"problem":"no"}""", fake.sent().last())
    }

    private fun HomeData.terms(): List<HomeTerm> = groups.flatMap { it.terms }

    private fun home(session: LiveSessionDto): HomeData = Board(live = mapOf("mac" to mapOf("one" to session))).toHome(
        hereMacId = "mac",
        isConnected = true,
        nowMs = 10L,
        shells = emptyMap(),
        opened = emptyMap(),
        seen = emptySet(),
        names = state.names,
        hidden = state.hidden,
    )

    private fun session() = LiveSessionDto(
        accountId = "a",
        alias = "personal",
        project = "Otto",
        cwd = "~/Otto/app",
        state = LiveState.Idle,
        repo = AgentRepoDto(hub = "Otto", name = "Otto · app", path = "~/Otto/app"),
        updatedAt = 1L,
    )

    private companion object {
        const val KEY = "t:mac/one"
    }
}
