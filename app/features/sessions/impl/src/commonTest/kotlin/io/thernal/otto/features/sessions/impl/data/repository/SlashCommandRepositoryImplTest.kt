package io.thernal.otto.features.sessions.impl.data.repository

import dev.mokkery.answering.returns
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.sessions.impl.domain.model.SlashSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

class SlashCommandRepositoryImplTest {
    private val commandSharedRepository = mock<CommandSharedRepository> {
        everySuspend { run(any(), CommandName.SlashCommands, any()) } returns CommandOutcome.Done(output = MENU)
    }
    private val repository = SlashCommandRepositoryImpl(commandSharedRepository = commandSharedRepository)

    @Test
    fun `the menu is read from the computer, and the next chat has it at once`() = runTest {
        val first = repository.slashCommands(macId = "m1", sessionId = "s1").toList()
        assertEquals(1, first.size)
        val menu = first.single()
        assertEquals(listOf("compact", "model", "deploy"), menu.map { command -> command.name })
        assertEquals(
            listOf(SlashSource.BuiltIn, SlashSource.BuiltIn, SlashSource.Skill),
            menu.map { command -> command.source },
        )
        assertEquals(listOf(false, true, false), menu.map { command -> command.isDialog })
        assertEquals("<model>", menu[1].args)

        assertEquals(2, repository.slashCommands(macId = "m1", sessionId = "s1").toList().size, "kept, then read again")
        assertEquals(1, repository.slashCommands(macId = "m1", sessionId = "s2").toList().size, "another session's own")
    }

    @Test
    fun `a computer that does not answer is a failure, after what was kept`() = runTest {
        repository.slashCommands(macId = "m1", sessionId = "s1").collect()
        everySuspend { commandSharedRepository.run(any(), any(), any()) } returns CommandOutcome.Unanswered
        val shown = mutableListOf<Int>()
        assertFailsWith<Failure> {
            repository.slashCommands(macId = "m1", sessionId = "s1").collect { menu -> shown += menu.size }
        }
        assertEquals(listOf(3), shown)
    }
}

private const val MENU = """{"commands": [
    {"name": "compact", "description": "Compact", "args": "[instructions]", "source": "builtin"},
    {"name": "model", "description": "Switch", "args": "<model>", "source": "builtin", "dialog": true},
    {"name": "deploy", "description": "Deploy", "source": "skill", "future": 1}
]}"""
