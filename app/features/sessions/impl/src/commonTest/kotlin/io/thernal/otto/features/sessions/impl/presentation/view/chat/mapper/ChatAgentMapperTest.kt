package io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper

import io.thernal.otto.core.designsystem.components.subagents.DsSubagentsStatus
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatSubagent
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ChatAgentMapperTest {
    @Test
    fun `an agent lists the agents it started the ones that wait first then those that work idle done`() {
        val sessions = listOf(
            session("p", SessionState.Working),
            session("done", SessionState.Done, parentId = "p"),
            session("work", SessionState.Working, parentId = "p"),
            session("ask", SessionState.Asks, parentId = "p", lastLine = "Which rail?"),
            session("idle", SessionState.Idle, parentId = "p"),
            session("grand", SessionState.Asks, parentId = "work"),
            session("other", SessionState.Asks, parentId = "q", macId = "-other"),
        )

        val agent = sessions.first().toChatAgent(sessions = sessions, timeZone = TimeZone.UTC)

        assertEquals(listOf("ask", "work", "idle", "done"), agent.subagents.map { it.id })
        assertEquals(
            ChatSubagent(id = "ask", name = "ask", state = SessionState.Asks, line = "Which rail?"),
            agent.subagents.first(),
        )
    }

    @Test
    fun `an agent that started none has none`() {
        val sessions = listOf(session("p", SessionState.Working))

        assertTrue(sessions.first().toChatAgent(sessions = sessions, timeZone = TimeZone.UTC).subagents.isEmpty())
    }

    @Test
    fun `the key is amber while one waits tonal while one works quiet otherwise`() {
        fun status(vararg states: SessionState): DsSubagentsStatus {
            return states.mapIndexed { index, state -> ChatSubagent("s$index", "s$index", state, null) }
                .toSubagentsStatus()
        }

        assertEquals(DsSubagentsStatus.Waiting, status(SessionState.Working, SessionState.Permission))
        assertEquals(DsSubagentsStatus.Waiting, status(SessionState.Failed, SessionState.Done))
        assertEquals(DsSubagentsStatus.Running, status(SessionState.Working, SessionState.Done))
        assertEquals(DsSubagentsStatus.Done, status(SessionState.Idle, SessionState.Done))
    }
}

private fun session(
    id: String,
    state: SessionState,
    parentId: String? = null,
    lastLine: String? = null,
    macId: String = "-mac",
): LiveSession {
    return LiveSession(
        macId = macId,
        id = id,
        accountId = "a1",
        alias = "personal",
        project = id,
        cwd = "~/Projects/otto",
        state = state,
        title = null,
        lastLine = lastLine,
        model = null,
        context = null,
        isInTmux = true,
        updatedAt = 0,
        parentId = parentId,
    )
}
