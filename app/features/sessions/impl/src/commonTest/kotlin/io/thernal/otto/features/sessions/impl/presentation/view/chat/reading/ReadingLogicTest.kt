package io.thernal.otto.features.sessions.impl.presentation.view.chat.reading

import io.thernal.otto.features.sessions.impl.domain.model.SpokenMessage
import io.thernal.otto.features.sessions.impl.domain.repository.ReadingRepository
import io.thernal.otto.features.sessions.impl.presentation.view.chat.reading.contract.ReadingEffect
import io.thernal.otto.features.sessions.impl.presentation.view.chat.reading.contract.ReadingIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.reading.contract.ReadingState
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode
import dev.mokkery.verifySuspend
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.testing.storeTest
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class ReadingLogicTest {
    private val speech = SpokenMessage(bytes = byteArrayOf(1, 2, 3), durationMs = 2400)
    private val readingRepository = mock<ReadingRepository> {
        every { isAvailable } returns true
        everySuspend { speech(any(), any(), any()) } returns speech
        everySuspend { play(any()) } calls { delay(PLAY_MS) }
    }

    @Test
    fun `a message is said by the Mac and then played to its end`() = runTest {
        storeTest<ReadingState, ReadingIntent, ReadingEffect>(ReadingState.Idle, logic()) {
            send(ReadingIntent.Read(messageId = "a1"))
            expectState { ReadingState.Reading(messageId = "a1", isPlaying = false) }
            expectState { ReadingState.Reading(messageId = "a1", isPlaying = true) }

            advance(PLAY_MS)
            expectState { ReadingState.Idle }
        }

        verifySuspend(VerifyMode.exactly(1)) {
            readingRepository.speech(macId = MAC_ID, sessionId = SESSION_ID, messageId = "a1")
        }
        verifySuspend(VerifyMode.exactly(1)) { readingRepository.play(speech) }
    }

    @Test
    fun `another message stops the one being read and stop stops it`() = runTest {
        everySuspend { readingRepository.play(any()) } calls { awaitCancellation() }
        storeTest<ReadingState, ReadingIntent, ReadingEffect>(ReadingState.Idle, logic()) {
            send(ReadingIntent.Read(messageId = "a1"))
            expectState { ReadingState.Reading(messageId = "a1", isPlaying = false) }
            expectState { ReadingState.Reading(messageId = "a1", isPlaying = true) }

            send(ReadingIntent.Read(messageId = "a2"))
            expectState { ReadingState.Reading(messageId = "a2", isPlaying = false) }
            expectState { ReadingState.Reading(messageId = "a2", isPlaying = true) }

            send(ReadingIntent.Stop)
            expectState { ReadingState.Idle }
        }
    }

    @Test
    fun `a Mac that does not say it says why`() = runTest {
        everySuspend { readingRepository.speech(any(), any(), any()) } throws
            Failure(message = "the Mac did not answer")
        storeTest<ReadingState, ReadingIntent, ReadingEffect>(ReadingState.Idle, logic()) {
            send(ReadingIntent.Read(messageId = "a1"))
            expectState { ReadingState.Reading(messageId = "a1", isPlaying = false) }
            expectEffect(ReadingEffect.Failed(reason = "the Mac did not answer"))
            expectState { ReadingState.Idle }
        }

        verifySuspend(VerifyMode.not) { readingRepository.play(any()) }
    }

    @Test
    fun `a phone that cannot play reads nothing`() = runTest {
        every { readingRepository.isAvailable } returns false
        storeTest<ReadingState, ReadingIntent, ReadingEffect>(ReadingState.Idle, logic()) {
            expectState { ReadingState.Unavailable }

            send(ReadingIntent.Read(messageId = "a1"))
        }

        verifySuspend(VerifyMode.not) { readingRepository.speech(any(), any(), any()) }
    }

    private fun logic(): ReadingLogic {
        return ReadingLogic(macId = MAC_ID, sessionId = SESSION_ID, readingRepository = readingRepository)
    }
}

private const val MAC_ID = "q7ZpX2mN4vB8kT1w"
private const val SESSION_ID = "5f1c2e9a"
private const val PLAY_MS = 2400L
