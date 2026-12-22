package io.thernal.otto.features.otto.impl.presentation.view.otto.dictation

import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.otto.impl.presentation.view.otto.dictation.contract.OttoDictationEffect
import io.thernal.otto.features.otto.impl.presentation.view.otto.dictation.contract.OttoDictationIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.dictation.contract.OttoDictationState
import io.thernal.otto.features.sessions.api.domain.model.Speech
import io.thernal.otto.features.sessions.api.domain.repository.SpeechSharedRepository
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class OttoDictationLogicTest {
    private val speechSharedRepository = mock<SpeechSharedRepository> {
        every { isAvailable } returns true
    }

    @Test
    fun `what is heard goes after the draft until a pause ends it`() = runTest {
        every { speechSharedRepository.listen() } returns flowOf(
            speech("open an"),
            speech("open an agent", isFinal = true),
        )
        storeTest<OttoDictationState, OttoDictationIntent, OttoDictationEffect>(OttoDictationState.Idle, logic()) {
            send(OttoDictationIntent.Listen(draft = "Otto, "))

            expectState { OttoDictationState.Listening(before = "Otto, ") }
            expectEffect(OttoDictationEffect.Heard(draft = "Otto, open an"))
            expectEffect(OttoDictationEffect.Heard(draft = "Otto, open an agent"))
            expectState { OttoDictationState.Idle }
        }
    }

    @Test
    fun `a pause with nothing heard says so`() = runTest {
        every { speechSharedRepository.listen() } returns flowOf(speech("", isFinal = true))
        storeTest<OttoDictationState, OttoDictationIntent, OttoDictationEffect>(OttoDictationState.Idle, logic()) {
            send(OttoDictationIntent.Listen(draft = ""))

            expectState { OttoDictationState.Listening(before = "") }
            expectEffect(OttoDictationEffect.Heard(draft = ""))
            expectEffect(OttoDictationEffect.NothingHeard)
            expectState { OttoDictationState.Idle }
        }
    }

    @Test
    fun `a recognizer that fails says why`() = runTest {
        every { speechSharedRepository.listen() } returns flow {
            throw Failure(
                message = "the recognizer has no az-AZ",
            )
        }
        storeTest<OttoDictationState, OttoDictationIntent, OttoDictationEffect>(OttoDictationState.Idle, logic()) {
            send(OttoDictationIntent.Listen(draft = "Otto"))

            expectState { OttoDictationState.Listening(before = "Otto") }
            expectEffect(OttoDictationEffect.Failed(reason = "the recognizer has no az-AZ"))
            expectState { OttoDictationState.Idle }
        }
    }

    @Test
    fun `stopped the draft keeps what was heard and nothing more is said`() = runTest {
        every { speechSharedRepository.listen() } returns flow {
            emit(speech("open an"))
            awaitCancellation()
        }
        storeTest<OttoDictationState, OttoDictationIntent, OttoDictationEffect>(OttoDictationState.Idle, logic()) {
            send(OttoDictationIntent.Listen(draft = "Otto"))
            skipAll()

            send(OttoDictationIntent.Stop)

            expectState { OttoDictationState.Idle }
            expectNoItems()
        }
    }

    @Test
    fun `a phone without a recognizer never listens`() = runTest {
        every { speechSharedRepository.isAvailable } returns false
        storeTest<OttoDictationState, OttoDictationIntent, OttoDictationEffect>(OttoDictationState.Idle, logic()) {
            expectState { OttoDictationState.Unavailable }

            send(OttoDictationIntent.Listen(draft = "Otto"))

            expectNoItems()
            assertEquals(OttoDictationState.Unavailable, state)
        }
    }

    private fun logic(): OttoDictationLogic {
        return OttoDictationLogic(speechSharedRepository = speechSharedRepository)
    }
}

private fun speech(
    text: String,
    isFinal: Boolean = false,
): Speech {
    return Speech(text = text, isFinal = isFinal)
}
