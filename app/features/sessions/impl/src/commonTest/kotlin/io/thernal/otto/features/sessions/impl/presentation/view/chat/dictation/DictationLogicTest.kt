package io.thernal.otto.features.sessions.impl.presentation.view.chat.dictation

import io.thernal.otto.features.sessions.api.domain.model.Speech
import io.thernal.otto.features.sessions.impl.domain.repository.SpeechRepository
import io.thernal.otto.features.sessions.impl.presentation.view.chat.dictation.contract.DictationEffect
import io.thernal.otto.features.sessions.impl.presentation.view.chat.dictation.contract.DictationIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.dictation.contract.DictationState
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.testing.storeTest
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class DictationLogicTest {
    private val speechRepository = mock<SpeechRepository> {
        every { isAvailable } returns true
    }

    @Test
    fun `what is heard goes after the draft until a pause ends it`() = runTest {
        every { speechRepository.listen() } returns flowOf(speech("then tag"), speech("then tag it", isFinal = true))
        storeTest<DictationState, DictationIntent, DictationEffect>(DictationState.Idle, logic()) {
            send(DictationIntent.Listen(draft = "Push it "))

            expectState { DictationState.Listening(before = "Push it ") }
            expectEffect(DictationEffect.Heard(draft = "Push it then tag"))
            expectEffect(DictationEffect.Heard(draft = "Push it then tag it"))
            expectState { DictationState.Idle }
        }
    }

    @Test
    fun `a pause with nothing heard says so`() = runTest {
        every { speechRepository.listen() } returns flowOf(speech("", isFinal = true))
        storeTest<DictationState, DictationIntent, DictationEffect>(DictationState.Idle, logic()) {
            send(DictationIntent.Listen(draft = ""))

            expectState { DictationState.Listening(before = "") }
            expectEffect(DictationEffect.Heard(draft = ""))
            expectEffect(DictationEffect.NothingHeard)
            expectState { DictationState.Idle }
        }
    }

    @Test
    fun `a recognizer that fails says why`() = runTest {
        every { speechRepository.listen() } returns flow { throw Failure(message = "the recognizer has no az-AZ") }
        storeTest<DictationState, DictationIntent, DictationEffect>(DictationState.Idle, logic()) {
            send(DictationIntent.Listen(draft = "Push it"))

            expectState { DictationState.Listening(before = "Push it") }
            expectEffect(DictationEffect.Failed(reason = "the recognizer has no az-AZ"))
            expectState { DictationState.Idle }
        }
    }

    @Test
    fun `stopped the draft keeps what was heard and nothing more is said`() = runTest {
        every { speechRepository.listen() } returns flow {
            emit(speech("then tag"))
            awaitCancellation()
        }
        storeTest<DictationState, DictationIntent, DictationEffect>(DictationState.Idle, logic()) {
            send(DictationIntent.Listen(draft = "Push it"))
            skipAll()

            send(DictationIntent.Stop)

            expectState { DictationState.Idle }
            expectNoItems()
        }
    }

    @Test
    fun `a phone without a recognizer never listens`() = runTest {
        every { speechRepository.isAvailable } returns false
        storeTest<DictationState, DictationIntent, DictationEffect>(DictationState.Idle, logic()) {
            expectState { DictationState.Unavailable }

            send(DictationIntent.Listen(draft = "Push it"))

            expectNoItems()
            assertEquals(DictationState.Unavailable, state)
        }
    }

    private fun logic(): DictationLogic {
        return DictationLogic(speechRepository = speechRepository)
    }
}

private fun speech(
    text: String,
    isFinal: Boolean = false,
): Speech {
    return Speech(text = text, isFinal = isFinal)
}
