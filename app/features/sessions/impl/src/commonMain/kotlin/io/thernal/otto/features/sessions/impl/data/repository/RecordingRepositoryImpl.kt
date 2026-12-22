package io.thernal.otto.features.sessions.impl.data.repository

import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.sessions.impl.data.source.AudioRemoteDataSource
import io.thernal.otto.features.sessions.impl.data.source.RecorderLocalDataSource
import io.thernal.otto.features.sessions.impl.domain.repository.RecordingRepository
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.protocol.AudioDto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.io.encoding.Base64
import io.thernal.otto.core.platform.api.domain.ServerClock
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/**
 * The recording goes to `/audio` first, then a `transcribe` command naming it, whose output is the text. A recording
 * no Mac read — not sent, refused, unanswered — is withdrawn with its command.
 */
class RecordingRepositoryImpl(
    private val recorderLocalDataSource: RecorderLocalDataSource,
    private val audioRemoteDataSource: AudioRemoteDataSource,
    private val authSharedRepository: AuthSharedRepository,
    private val commandSharedRepository: CommandSharedRepository,
    clock: Clock = Clock.System,
    private val serverClock: ServerClock = ServerClock { clock.now().toEpochMilliseconds() },
) : RecordingRepository {
    override val isAvailable: Boolean
        get() = recorderLocalDataSource.isAvailable

    override fun start() {
        recorderLocalDataSource.start()
    }

    override suspend fun transcribe(
        macId: String,
        sessionId: String,
    ): String {
        val audio = recordedAudio()
        val id = audioRemoteDataSource.newId()
        val outcome = safeCall {
            send(macId = macId, id = id, audio = audio)
            commandSharedRepository.run(
                macId = macId,
                name = CommandName.Transcribe,
                args = mapOf(AUDIO_ID to id, SESSION_ID to sessionId),
            )
        }.getOrElse { failure ->
            withdraw(macId = macId, id = id)
            throw failure
        }
        if (outcome is CommandOutcome.Rejected || outcome == CommandOutcome.Unanswered) {
            withdraw(macId = macId, id = id)
        }
        return outcome.toText()
    }

    override fun cancel() {
        recorderLocalDataSource.cancel()
    }

    private suspend fun recordedAudio(): AudioDto {
        val recorded = recorderLocalDataSource.stop() ?: throw Failure(message = "Nothing was recorded")
        val deviceId = authSharedRepository.pairedDeviceId().first() ?: throw Failure(message = "Not paired")
        return AudioDto(
            deviceId = deviceId,
            mime = MIME,
            data = Base64.encode(recorded.bytes),
            durationMs = recorded.durationMs,
            createdAt = serverClock.now(),
        )
    }

    private suspend fun send(
        macId: String,
        id: String,
        audio: AudioDto,
    ) {
        withTimeoutOrNull(SendTimeout) { audioRemoteDataSource.send(macId = macId, id = id, audio = audio) }
            ?: throw Failure(message = "The recording was not sent")
    }

    private fun CommandOutcome.toText(): String {
        val error = when (this) {
            is CommandOutcome.Done -> return output.orEmpty().trim()
            is CommandOutcome.Failed -> error
            is CommandOutcome.Rejected -> error
            CommandOutcome.Unanswered -> "The computer did not answer"
        }
        throw Failure(message = error)
    }

    /** Best effort, waited on only briefly: offline the delete stays queued for the connection. */
    private suspend fun withdraw(
        macId: String,
        id: String,
    ) {
        withTimeoutOrNull(WithdrawWait) { safeCall { audioRemoteDataSource.withdraw(macId = macId, id = id) } }
    }
}

private const val MIME = "audio/mp4"
private const val AUDIO_ID = "audioId"
private const val SESSION_ID = "sessionId"

/** A recording of 5 minutes is about 1.6 MB as base64: longer than a command takes to send. */
private val SendTimeout = 30.seconds
private val WithdrawWait = 1.seconds
