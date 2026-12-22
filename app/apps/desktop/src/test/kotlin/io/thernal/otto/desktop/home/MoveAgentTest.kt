package io.thernal.otto.desktop.home

import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.core.protocol.AgentRepoDto
import io.thernal.otto.core.protocol.LimitWindowDto
import io.thernal.otto.core.protocol.LimitsDto
import io.thernal.otto.core.protocol.LiveSessionDto
import io.thernal.otto.core.protocol.LiveState
import io.thernal.otto.core.protocol.MacDto
import io.thernal.otto.desktop.board.Board
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** An agent's work moved to another account: what is offered, what is asked of the daemon, what its tab does then. */
class MoveAgentTest {
    private val prefs = Preferences.userRoot().node("io/thernal/otto/test-move-${System.nanoTime()}")
    private val state = HomeState(prefs)
    private val sent = mutableListOf<Pair<String, Map<String, String>>>()
    private var answer: CommandResult = CommandResult.Done("""{"sessionId":"new"}""")
    private val controller = HomeController(CoroutineScope(Dispatchers.Unconfined), state) { name, args ->
        sent += name to args
        answer
    }

    @AfterTest
    fun forget() {
        prefs.removeNode()
    }

    @Test
    fun `the other accounts of its computer are offered, the one with the most left first`() {
        val data = home()
        assertEquals(listOf("fresh", "client"), data.otherAccounts(data.agent()).map { it.name })
    }

    @Test
    fun `one press moves the work, and its tab and name go along`() {
        val agent = home().agent()
        state.tabOf["Otto/app"] = agent.key
        state.rename("t:${agent.key}", "Login")
        controller.moveAgent(agent, "client")
        assertEquals("switchAlias" to mapOf("macId" to "mac", "sessionId" to "old", "alias" to "client"), sent.single())
        assertEquals("mac/new", state.tabOf["Otto/app"])
        assertEquals(mapOf("t:mac/new" to "Login"), state.names.toMap())
    }

    @Test
    fun `a move refused leaves the tab where it is and says why`() {
        val agent = home().agent()
        state.tabOf["Otto/app"] = agent.key
        answer = CommandResult.Failed("no alias client on this computer")
        controller.moveAgent(agent, "client")
        assertEquals(agent.key, state.tabOf["Otto/app"])
        assertTrue(state.toast?.text.orEmpty().endsWith("no alias client on this computer"))
    }

    private fun HomeData.agent(): HomeTerm = checkNotNull(term("mac/old"))

    private fun home(): HomeData = Board(
        live = mapOf("mac" to mapOf("old" to session())),
        macs = mapOf(
            "mac" to MacDto(name = "Home", startedAt = 1L, lastSeenAt = 10L, aliases = mapOf("personal" to "a", "client" to "b", "fresh" to "c")),
            "other" to MacDto(name = "Work", startedAt = 1L, lastSeenAt = 10L, aliases = mapOf("elsewhere" to "d")),
        ),
        limits = mapOf("b" to LimitsDto(fiveHour = LimitWindowDto(usedPercentage = 40, resetsAt = 20L), updatedAt = 1L)),
    ).toHome(hereMacId = "mac", isConnected = true, nowMs = 10L, shells = emptyMap(), opened = emptyMap(), seen = emptySet())

    private fun session() = LiveSessionDto(
        accountId = "a",
        alias = "personal",
        project = "Otto",
        cwd = "~/Otto/app",
        state = LiveState.Failed,
        repo = AgentRepoDto(hub = "Otto", name = "Otto · app", path = "~/Otto/app"),
        updatedAt = 1L,
    )
}
