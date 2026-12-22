package io.thernal.otto.features.sessions.impl.data.repository

import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.sessions.impl.data.mapper.toSpokenMessage
import io.thernal.otto.features.sessions.impl.data.model.SpokenMessageDto
import io.thernal.otto.features.sessions.impl.data.source.PlayerLocalDataSource
import io.thernal.otto.features.sessions.impl.domain.model.SpokenMessage
import io.thernal.otto.features.sessions.impl.domain.repository.ReadingRepository
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.protocol.ProtocolJson

/** The Mac says a message as a `tts` command's output, the sound file in it (`docs/protocol` → `/commands`). */
class ReadingRepositoryImpl(
    private val playerLocalDataSource: PlayerLocalDataSource,
    private val commandSharedRepository: CommandSharedRepository,
) : ReadingRepository {
    override val isAvailable: Boolean
        get() = playerLocalDataSource.isAvailable

    override suspend fun speech(
        macId: String,
        sessionId: String,
        messageId: String,
    ): SpokenMessage {
        val outcome = commandSharedRepository.run(
            macId = macId,
            name = CommandName.Tts,
            args = mapOf(SESSION_ID to sessionId, MESSAGE_ID to messageId),
        )
        return ProtocolJson.decodeFromString(deserializer = SpokenMessageDto.serializer(), string = outcome.toOutput())
            .toSpokenMessage()
    }

    override suspend fun play(speech: SpokenMessage) {
        playerLocalDataSource.play(bytes = speech.bytes)
    }

    private fun CommandOutcome.toOutput(): String {
        val error = when (this) {
            is CommandOutcome.Done -> output?.let { output -> return output } ?: "The computer said nothing"
            is CommandOutcome.Failed -> error
            is CommandOutcome.Rejected -> error
            CommandOutcome.Unanswered -> "The computer did not answer"
        }
        throw Failure(message = error)
    }
}

private const val SESSION_ID = "sessionId"
private const val MESSAGE_ID = "messageId"
