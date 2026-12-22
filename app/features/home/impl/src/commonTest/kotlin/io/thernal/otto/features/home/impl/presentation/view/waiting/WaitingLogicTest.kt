package io.thernal.otto.features.home.impl.presentation.view.waiting

import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.asks.api.domain.model.AskKind
import io.thernal.otto.features.asks.api.domain.model.AskOption
import io.thernal.otto.features.home.impl.FakeAskSharedRepository
import io.thernal.otto.features.home.impl.FakeFinishedSeenRepository
import io.thernal.otto.features.home.impl.FakeSessionSharedRepository
import io.thernal.otto.features.home.impl.HomeFixtures.NOW
import io.thernal.otto.features.home.impl.HomeFixtures.ago
import io.thernal.otto.features.home.impl.HomeFixtures.ask
import io.thernal.otto.features.home.impl.HomeFixtures.session
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingIntent
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingState
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingReply
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

class WaitingLogicTest {
    private val askSharedRepository = FakeAskSharedRepository()
    private val sessionSharedRepository = FakeSessionSharedRepository()
    private val finishedSeenRepository = FakeFinishedSeenRepository()

    private fun logic(): WaitingLogic {
        return WaitingLogic(
            askSharedRepository = askSharedRepository,
            sessionSharedRepository = sessionSharedRepository,
            finishedSeenRepository = finishedSeenRepository,
            ticks = flowOf(NOW),
        )
    }

    @Test
    fun `a permission is answered from its card`() = runTest {
        askSharedRepository.asks.value = listOf(ask(id = "q"))

        storeTest(WaitingState(), logic()) {
            skipAll()
            assertEquals(
                listOf(false, true),
                state.asks.single().answers.map { (it.reply as WaitingReply.Permit).isAllowed },
            )

            send(WaitingIntent.Answer(askId = "q", reply = WaitingReply.Permit(isAllowed = true)))
            skipAll()

            assertEquals(listOf("q:Allow"), askSharedRepository.sent)
            assertEquals(0, state.asks.size)
        }
    }

    @Test
    fun `a choice offers its options, the last one first in weight`() = runTest {
        val options = listOf(AskOption(id = "1", label = "No"), AskOption(id = "2", label = "Yes"))
        askSharedRepository.asks.value = listOf(ask(id = "q", kind = AskKind.Choice, options = options))

        storeTest(WaitingState(), logic()) {
            skipAll()
            send(WaitingIntent.Answer(askId = "q", reply = state.asks.single().answers.last().reply))
            skipAll()

            assertEquals(listOf("q:2"), askSharedRepository.sent)
        }
    }

    @Test
    fun `a finished agent waits until the owner says done`() = runTest {
        sessionSharedRepository.sessions.value = listOf(
            session(id = "old", state = SessionState.Done, finishedAt = ago(minutes = 30)),
            session(id = "new", state = SessionState.Done, finishedAt = ago(minutes = 2)),
        )

        storeTest(WaitingState(), logic()) {
            skipAll()
            assertEquals(listOf("mac|new", "mac|old"), state.looks.map { look -> look.key })

            val look = state.looks.first()
            send(WaitingIntent.Done(key = look.key, finishedAt = look.finishedAt))
            skipAll()

            assertEquals(listOf("mac|old"), state.looks.map { it.key })
        }
    }
}
