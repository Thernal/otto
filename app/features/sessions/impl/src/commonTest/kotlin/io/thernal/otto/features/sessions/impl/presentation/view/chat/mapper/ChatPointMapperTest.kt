package io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper

import io.thernal.otto.features.sessions.api.domain.model.AgentChoice
import io.thernal.otto.features.sessions.api.domain.model.AgentPoint
import io.thernal.otto.features.sessions.api.domain.model.AgentPointKind
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.api.presentation.navigation.SessionAnchor
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAgent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAsk
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAskKind
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAskOption
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatPointKind
import kotlinx.collections.immutable.persistentListOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChatPointMapperTest {
    @Test
    fun `a link to a question lands on its ask`() {
        val state = ChatState(anchor = SessionAnchor.Ask(askId = "-a"), agent = agent(SessionState.Asks), ask = ASK)

        assertTrue(state.toChatPoint()?.isLanded == true)
        assertEquals(false, state.copy(anchor = SessionAnchor.Ask(askId = "-old")).toChatPoint()?.isLanded)
    }

    @Test
    fun `a link to each other point lands on it`() {
        val landings = mapOf(
            SessionAnchor.Permission to (SessionState.Permission to ChatPointKind.Permission),
            SessionAnchor.Screen to (SessionState.Stuck to ChatPointKind.Screen),
            SessionAnchor.Failure to (SessionState.Failed to ChatPointKind.Failure),
            SessionAnchor.Result to (SessionState.Done to ChatPointKind.Done),
        )
        landings.forEach { (anchor, expected) ->
            val (state, kind) = expected
            val point = ChatState(anchor = anchor, agent = agent(state)).toChatPoint()

            assertEquals(kind, point?.kind)
            assertEquals(true, point?.isLanded)
        }
    }

    @Test
    fun `a stuck screen shows its own menu though an ask is open`() {
        val screen = AgentPoint(
            kind = AgentPointKind.Screen,
            askId = null,
            command = null,
            excerpt = "\nNew MCP server\n❯ 1. Use it",
            choices = listOf(AgentChoice(label = "Use it", sub = null, isPick = true, keys = listOf("Enter"))),
            escKeys = listOf("Escape"),
        )
        val point = ChatState(agent = agent(SessionState.Stuck, point = screen), ask = ASK).toChatPoint()

        assertEquals("New MCP server", point?.title)
        assertEquals("Escape", point?.escapeKeys)
        assertEquals(listOf("Use it"), point?.choices?.map { choice -> choice.id })
    }

    @Test
    fun `a permission's ask answers by its options' ids`() {
        val point = ChatState(agent = agent(SessionState.Permission), ask = ASK).toChatPoint()

        assertEquals(listOf("allow"), point?.choices?.map { choice -> choice.id })
    }

    @Test
    fun `an agent at work has no point`() {
        assertNull(ChatState(agent = agent(SessionState.Working)).toChatPoint())
    }
}

private fun agent(
    state: SessionState,
    point: AgentPoint? = null,
): ChatAgent {
    return ChatAgent(
        name = "Taps",
        state = state,
        repo = "Otto",
        path = "~/Projects/Otto",
        branch = null,
        isWorktree = false,
        model = null,
        account = "personal",
        context = null,
        parentId = null,
        parentName = null,
        childCount = 0,
        descendantCount = 0,
        lastLine = null,
        since = 0,
        sinceTime = "14:02",
        point = point,
    )
}

private val ASK = ChatAsk(
    id = "-a",
    kind = ChatAskKind.Permission,
    title = "Bash",
    text = "cargo test",
    options = persistentListOf(ChatAskOption(id = "allow", label = "Allow")),
    questions = persistentListOf(),
)
