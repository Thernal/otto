package io.thernal.otto.features.sessions.impl.data.repository

import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.sessions.impl.data.mapper.toSlashCommand
import io.thernal.otto.features.sessions.impl.data.model.SlashCommandsDto
import io.thernal.otto.features.sessions.impl.domain.model.SlashCommand
import io.thernal.otto.features.sessions.impl.domain.repository.SlashCommandRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException

/** Each session's menu is kept, by `macId|sessionId`, while the app runs: the next chat of it opens with it. */
class SlashCommandRepositoryImpl(
    private val commandSharedRepository: CommandSharedRepository,
) : SlashCommandRepository {
    private val kept = mutableMapOf<String, List<SlashCommand>>()
    private val keeping = Mutex()

    override fun slashCommands(
        macId: String,
        sessionId: String,
    ): Flow<List<SlashCommand>> {
        val key = "$macId|$sessionId"
        return flow {
            keeping.withLock { kept[key] }?.let { menu -> emit(menu) }
            val outcome = commandSharedRepository.run(
                macId = macId,
                name = CommandName.SlashCommands,
                args = mapOf(SESSION_ID to sessionId),
            )
            val menu = read(outcome)
            keeping.withLock { kept[key] = menu }
            emit(menu)
        }
    }

    private fun read(outcome: CommandOutcome): List<SlashCommand> {
        val error = when (outcome) {
            is CommandOutcome.Done -> null
            is CommandOutcome.Failed -> outcome.error
            is CommandOutcome.Rejected -> outcome.error
            CommandOutcome.Unanswered -> "The computer did not answer"
        }
        if (error != null) {
            throw Failure(message = error)
        }
        val output = (outcome as? CommandOutcome.Done)?.output.orEmpty()
        return try {
            ProtocolJson.decodeFromString(deserializer = SlashCommandsDto.serializer(), string = output)
                .commands
                .map { command -> command.toSlashCommand() }
        } catch (unreadable: SerializationException) {
            throw Failure(message = "The computer's slash commands are unreadable", cause = unreadable)
        }
    }
}

private const val SESSION_ID = "sessionId"
