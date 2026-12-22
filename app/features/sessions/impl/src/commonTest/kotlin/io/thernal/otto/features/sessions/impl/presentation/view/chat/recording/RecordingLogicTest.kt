package io.thernal.otto.features.sessions.impl.presentation.view.chat.recording

import io.thernal.otto.features.sessions.impl.domain.repository.RecordingRepository
import io.thernal.otto.features.sessions.impl.presentation.view.chat.recording.contract.RecordingEffect
import io.thernal.otto.features.sessions.impl.presentation.view.chat.recording.contract.RecordingIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.recording.contract.RecordingState
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify
import dev.mokkery.verify.VerifyMode
import dev.mokkery.verifySuspend
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.testing.storeTest
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.minutes

class RecordingLogicTest {
    private val recordingRepository = mock<RecordingRepository> {
        every { isAvailable } returns true
        every { start() } returns Unit
        every { cancel() } returns Unit
        everySuspend { transcribe(any(), any()) } returns "sonra tag et"
    }

    @Test
    fun `what the Mac wrote down goes after the draft`() = runTest {
        storeTest<RecordingState, RecordingIntent, RecordingEffect>(RecordingState.Idle, logic()) {
            send(RecordingIntent.Record(draft = "Push et, "))
            expectState { RecordingState.Recording(before = "Push et, ") }

            send(RecordingIntent.Finish)
            expectState { RecordingState.Transcribing(before = "Push et, ") }
            expectEffect(RecordingEffect.Written(draft = "Push et, sonra tag et"))
            expectState { RecordingState.Idle }
        }

        verifySuspend(VerifyMode.exactly(1)) { recordingRepository.transcribe(macId = MAC_ID, sessionId = SESSION_ID) }
        verify(VerifyMode.not) { recordingRepository.cancel() }
    }

    @Test
    fun `a recording is written down by itself after 5 minutes`() = runTest {
        storeTest<RecordingState, RecordingIntent, RecordingEffect>(RecordingState.Idle, logic()) {
            send(RecordingIntent.Record(draft = ""))
            expectState { RecordingState.Recording(before = "") }

            advance(5.minutes.inWholeMilliseconds)
            expectState { RecordingState.Transcribing(before = "") }
            expectEffect(RecordingEffect.Written(draft = "sonra tag et"))
            expectState { RecordingState.Idle }
        }
    }

    @Test
    fun `a dropped recording is thrown away`() = runTest {
        storeTest<RecordingState, RecordingIntent, RecordingEffect>(RecordingState.Idle, logic()) {
            send(RecordingIntent.Record(draft = ""))
            expectState { RecordingState.Recording(before = "") }

            send(RecordingIntent.Drop)
            expectState { RecordingState.Idle }
        }

        verify(VerifyMode.exactly(1)) { recordingRepository.cancel() }
        verifySuspend(VerifyMode.not) { recordingRepository.transcribe(any(), any()) }
    }

    @Test
    fun `a microphone that cannot be had or a Mac that fails says why`() = runTest {
        every { recordingRepository.start() } throws Failure(message = "the microphone is taken")
        storeTest<RecordingState, RecordingIntent, RecordingEffect>(RecordingState.Idle, logic()) {
            send(RecordingIntent.Record(draft = ""))
            expectEffect(RecordingEffect.Failed(reason = "the microphone is taken"))

            every { recordingRepository.start() } returns Unit
            everySuspend { recordingRepository.transcribe(any(), any()) } throws Failure(message = "nothing was heard")
            send(RecordingIntent.Record(draft = ""), RecordingIntent.Finish)
            expectState { RecordingState.Recording(before = "") }
            expectState { RecordingState.Transcribing(before = "") }
            expectEffect(RecordingEffect.Failed(reason = "nothing was heard"))
            expectState { RecordingState.Idle }
        }
    }

    private fun logic(): RecordingLogic {
        return RecordingLogic(macId = MAC_ID, sessionId = SESSION_ID, recordingRepository = recordingRepository)
    }
}

private const val MAC_ID = "q7ZpX2mN4vB8kT1w"
private const val SESSION_ID = "5f1c2e9a"
