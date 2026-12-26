package io.thernal.otto.features.people.impl.presentation.view.answer

import com.composables.icons.lucide.Check
import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.people.api.domain.model.PersonRequestState
import io.thernal.otto.features.people.impl.FakePeopleRepository
import io.thernal.otto.features.people.impl.domain.model.RequestAnswer
import io.thernal.otto.features.people.impl.presentation.preview.PreviewRequest
import io.thernal.otto.features.people.impl.presentation.view.answer.contract.AnswerEffect
import io.thernal.otto.features.people.impl.presentation.view.answer.contract.AnswerIntent
import io.thernal.otto.features.people.impl.presentation.view.answer.contract.AnswerState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

class AnswerLogicTest {
    private val people = FakePeopleRepository().apply { requests.value = listOf(PreviewRequest) }

    private fun logic(): AnswerLogic {
        return AnswerLogic(requestId = "r1", peopleRepository = people)
    }

    @Test
    fun `the project its values name is offered`() = runTest {
        storeTest(AnswerState(), logic()) {
            skipAll()

            assertEquals("Shopfront", state.project)
        }
    }

    @Test
    fun `with no project named, the one the command went to last`() = runTest {
        val asks = PreviewRequest.copy(params = emptyMap())
        people.requests.value = listOf(asks, asks.copy(id = "r0", state = PersonRequestState.Done, path = "~/atlas"))

        storeTest(AnswerState(), logic()) {
            skipAll()

            assertEquals("Atlas", state.project)
        }
    }

    @Test
    fun `with neither the owner chooses before it goes anywhere`() = runTest {
        people.requests.value = listOf(PreviewRequest.copy(params = emptyMap()))

        storeTest(AnswerState(), logic()) {
            skipAll()
            send(AnswerIntent.AllowOnce)
            skipAll()

            assertEquals(true, state.isChoosing)
            assertEquals(emptyList(), people.sent)
        }
    }

    @Test
    fun `allowing goes once the owner is checked, with what they were shown`() = runTest {
        storeTest(AnswerState(), logic()) {
            skipAll()
            send(AnswerIntent.AllowOnce)
            expectEffect(AnswerEffect.Check(request = PreviewRequest, answer = RequestAnswer.Once))
            assertEquals(emptyList(), people.sent)

            send(AnswerIntent.Confirmed(request = PreviewRequest, answer = RequestAnswer.Once))
            skipAll()

            assertEquals(listOf("Once r1 ~/shop"), people.sent)
        }
    }

    @Test
    fun `for good is asked about first`() = runTest {
        storeTest(AnswerState(), logic()) {
            skipAll()
            send(AnswerIntent.AskAlways)
            skipAll()
            assertEquals(true, state.isAskingAlways)

            send(AnswerIntent.AllowAlways)
            skipAll()
            assertEquals(false, state.isAskingAlways)
            assertEquals(emptyList(), people.sent)
        }
    }

    @Test
    fun `no goes at once and names no folder`() = runTest {
        storeTest(AnswerState(), logic()) {
            skipAll()
            send(AnswerIntent.Refuse)
            skipAll()

            assertEquals(listOf("No r1 nowhere"), people.sent)
        }
    }

    @Test
    fun `an answer the computer did not take leaves the request to answer again`() = runTest {
        people.isDown = true
        storeTest(AnswerState(), logic()) {
            skipAll()
            send(AnswerIntent.Refuse)
            skipAll()

            assertEquals(false, state.isSending)
            assertEquals(PreviewRequest, state.request)
        }
    }
}
