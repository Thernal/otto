package io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper

import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.impl.domain.model.SlashCommand
import io.thernal.otto.features.sessions.impl.domain.model.SlashSource
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAgent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatPhase
import io.thernal.otto.features.sessions.impl.presentation.view.chat.slash.contract.SlashState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.collections.immutable.persistentListOf

class ChatSlashMenuTest {
    private val state = ChatState(
        agent = agent(SessionState.Idle),
        phase = ChatPhase.Idle,
        isInTmux = true,
        slash = SlashState(
            commands = persistentListOf(
                command("compact"),
                command("context"),
                command("git:sync"),
                command("review"),
                command("review-pr"),
            ),
        ),
    )

    @Test
    fun `the commands that begin with the word come first, then those that hold it`() {
        assertEquals(listOf("compact", "context"), state.copy(draft = "/co").slashMenu().map { item -> item.name })
        assertEquals(listOf("git:sync"), state.copy(draft = "/sync").slashMenu().map { item -> item.name })
        assertEquals(5, state.copy(draft = "/").slashMenu().size)
    }

    @Test
    fun `the menu goes once a command is named whole, words follow it, or no slash leads`() {
        assertTrue(state.copy(draft = "/compact").slashMenu().isEmpty())
        assertTrue(state.copy(draft = "/compact keep the plan").slashMenu().isEmpty())
        assertTrue(state.copy(draft = "compact").slashMenu().isEmpty())
        assertEquals(listOf("review-pr"), state.copy(draft = "/review-").slashMenu().map { item -> item.name })
    }

    @Test
    fun `no menu while the words answer a question or the session takes no typing`() {
        assertTrue(state.copy(draft = "/co", isInTmux = false).slashMenu().isEmpty())
        assertTrue(state.copy(draft = "/co", phase = ChatPhase.Gone).slashMenu().isEmpty())
        assertTrue(state.copy(draft = "/co", agent = agent(SessionState.Stuck)).slashMenu().isEmpty())
    }
}

private fun command(name: String): SlashCommand {
    return SlashCommand(name = name, description = name, args = null, source = SlashSource.BuiltIn, isDialog = false)
}

private fun agent(state: SessionState): ChatAgent {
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
        point = null,
    )
}
