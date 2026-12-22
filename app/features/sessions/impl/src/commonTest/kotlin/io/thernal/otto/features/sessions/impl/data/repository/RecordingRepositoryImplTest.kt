package io.thernal.otto.features.sessions.impl.data.repository

import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.sessions.impl.data.source.AudioRemoteDataSourceImpl
import io.thernal.otto.features.sessions.impl.data.source.RecordedAudio
import io.thernal.otto.features.sessions.impl.data.source.RecorderLocalDataSource
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.firebase.database.testing.FakeRealtimeDatabase
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

class RecordingRepositoryImplTest {
    private val realtimeDatabase = FakeRealtimeDatabase()
    private val recorderLocalDataSource = mock<RecorderLocalDataSource> {
        everySuspend { stop() } returns RecordedAudio(bytes = "AAC".encodeToByteArray(), durationMs = 41_000)
    }
    private val authSharedRepository = mock<AuthSharedRepository> {
        every { pairedDeviceId() } returns flowOf(DEVICE_ID)
    }
    private val commandSharedRepository = mock<CommandSharedRepository>()
    private val recordingRepository = RecordingRepositoryImpl(
        recorderLocalDataSource = recorderLocalDataSource,
        audioRemoteDataSource = AudioRemoteDataSourceImpl(realtimeDatabase = realtimeDatabase),
        authSharedRepository = authSharedRepository,
        commandSharedRepository = commandSharedRepository,
        clock = object : Clock {
            override fun now(): Instant {
                return Instant.fromEpochMilliseconds(CREATED_AT)
            }
        },
    )

    @Test
    fun `the recording goes to the Mac and transcribe answers with its text`() = runTest {
        var sent: Map<String, String>? = null
        everySuspend {
            commandSharedRepository.run(
                any(),
                any(),
                any(),
            )
        } calls { (macId: String, name: CommandName, args: Map<String, String>) ->
            assertEquals(MAC_ID, macId)
            assertEquals(CommandName.Transcribe, name)
            sent = args
            assertEquals(JsonPrimitive("QUFD"), realtimeDatabase.get("audio/$MAC_ID/${args["audioId"]}/data"))
            assertEquals(JsonPrimitive("audio/mp4"), realtimeDatabase.get("audio/$MAC_ID/${args["audioId"]}/mime"))
            CommandOutcome.Done(output = " Push et, sonra tag et. ")
        }

        assertEquals("Push et, sonra tag et.", recordingRepository.transcribe(macId = MAC_ID, sessionId = SESSION_ID))
        assertEquals(SESSION_ID, sent?.get("sessionId"))
    }

    @Test
    fun `a recording no Mac took is withdrawn`() = runTest {
        lateinit var audioId: String
        everySuspend {
            commandSharedRepository.run(
                any(),
                any(),
                any(),
            )
        } calls { (_: String, _: CommandName, args: Map<String, String>) ->
            audioId = args.getValue("audioId")
            CommandOutcome.Unanswered
        }

        assertFailsWith<Failure> { recordingRepository.transcribe(macId = MAC_ID, sessionId = SESSION_ID) }
        assertNull(realtimeDatabase.get("audio/$MAC_ID/$audioId"))
    }

    @Test
    fun `nothing recorded is not sent`() = runTest {
        everySuspend { recorderLocalDataSource.stop() } returns null

        assertFailsWith<Failure> { recordingRepository.transcribe(macId = MAC_ID, sessionId = SESSION_ID) }
        assertNull(realtimeDatabase.get("audio"))
    }
}

private const val MAC_ID = "q7ZpX2mN4vB8kT1w"
private const val SESSION_ID = "5f1c2e9a"
private const val DEVICE_ID = "-OfQz3Ld9rT2kWm8bX1a"
private const val CREATED_AT = 1_793_000_400_000L
