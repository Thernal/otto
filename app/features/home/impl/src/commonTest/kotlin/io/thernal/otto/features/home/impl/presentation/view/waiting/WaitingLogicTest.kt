package io.thernal.otto.features.home.impl.presentation.view.waiting

import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.asks.api.domain.model.AskKind
import io.thernal.otto.features.asks.api.domain.model.AskOption
import io.thernal.otto.features.home.impl.FakeAskSharedRepository
import io.thernal.otto.features.home.impl.FakeNameRepository
import io.thernal.otto.features.home.impl.FakeOttoSharedRepository
import io.thernal.otto.features.home.impl.FakePeopleSharedRepository
import io.thernal.otto.features.home.impl.FakeSessionSharedRepository
import io.thernal.otto.features.home.impl.FakeWaitingMarkRepository
import io.thernal.otto.features.home.impl.HomeFixtures.NOW
import io.thernal.otto.features.home.impl.HomeFixtures.ago
import io.thernal.otto.features.home.impl.HomeFixtures.ask
import io.thernal.otto.features.home.impl.HomeFixtures.session
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingIntent
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingState
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingReply
import io.thernal.otto.features.people.api.domain.model.PersonRequestState
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.api.domain.model.WaitingMark
import io.thernal.otto.features.sessions.api.domain.model.WaitingMarks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

class WaitingLogicTest {
    private val askSharedRepository = FakeAskSharedRepository()
    private val sessionSharedRepository = FakeSessionSharedRepository()
    private val waitingMarkRepository = FakeWaitingMarkRepository()
    private val ottoSharedRepository = FakeOttoSharedRepository()
    private val peopleSharedRepository = FakePeopleSharedRepository()
    private val nameRepository = FakeNameRepository()

    private fun logic(): WaitingLogic {
        return WaitingLogic(
            askSharedRepository = askSharedRepository,
            sessionSharedRepository = sessionSharedRepository,
            waitingMarkRepository = waitingMarkRepository,
            ottoSharedRepository = ottoSharedRepository,
            peopleSharedRepository = peopleSharedRepository,
            nameRepository = nameRepository,
            ticks = flowOf(NOW),
        )
    }

    @Test
    fun `what people ask comes first, then what ran without asking for a day`() = runTest {
        val always = PersonRequestState.Done
        peopleSharedRepository.ask(id = "ran", state = always, at = ago(minutes = 60), isAlways = true)
        peopleSharedRepository.ask(id = "old", state = always, at = ago(minutes = 25 * 60), isAlways = true)
        peopleSharedRepository.ask(id = "allowed once", state = always, at = ago(minutes = 5))
        peopleSharedRepository.ask(id = "asks", state = PersonRequestState.Asks, at = ago(minutes = 25 * 60))

        storeTest(WaitingState(), logic()) {
            skipAll()

            assertEquals(listOf("asks", "ran"), state.requests.map { request -> request.id })
        }
    }

    @Test
    fun `a file handed over waits until it is opened, for a week`() = runTest {
        ottoSharedRepository.hand(id = "new", at = ago(minutes = 2))
        ottoSharedRepository.hand(id = "old", at = ago(minutes = 8 * 24 * 60))

        storeTest(WaitingState(), logic()) {
            skipAll()
            assertEquals(listOf("new.md"), state.files.map { file -> file.name })

            ottoSharedRepository.files.value = emptyList()
            testScheduler.runCurrent()
            skipAll()
            assertEquals(true, state.isEmpty)
        }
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
            assertEquals(listOf("mac|new", "mac|old"), state.finished.map { row -> row.key })

            send(WaitingIntent.Done(key = "mac|new"))
            skipAll()
            assertEquals(listOf("mac|old"), state.finished.map { row -> row.key })

            // Another turn of it ended: it waits again.
            sessionSharedRepository.sessions.value = listOf(
                session(id = "new", state = SessionState.Done, finishedAt = ago(minutes = 1)),
            )
            advance(1)
            skipAll()
            assertEquals(listOf("mac|new"), state.finished.map { row -> row.key })
        }
    }

    @Test
    fun `a name given to an agent goes to its computer`() = runTest {
        sessionSharedRepository.sessions.value = listOf(
            session(id = "a", state = SessionState.Done, finishedAt = ago(minutes = 1)),
        )

        storeTest(WaitingState(), logic()) {
            skipAll()
            send(WaitingIntent.Name(key = "mac|a", name = "Search"), WaitingIntent.Name(key = "mac|gone", name = "No"))
            skipAll()

            assertEquals(listOf("mac|a" to "Search"), nameRepository.named.toList())
        }
    }

    @Test
    fun `an opened agent waits on, looked at, and all that finished are done with at once`() = runTest {
        sessionSharedRepository.sessions.value = listOf(
            session(id = "a", state = SessionState.Done, finishedAt = ago(minutes = 3)),
            session(id = "b", state = SessionState.Done, finishedAt = ago(minutes = 2)),
            session(id = "c", state = SessionState.Done, finishedAt = ago(minutes = 1)),
        )
        waitingMarkRepository.marks.value = WaitingMarks(
            marks = mapOf(
                WaitingMark.Read to mapOf("mac|b" to ago(minutes = 2)),
                WaitingMark.Later to mapOf("mac|c" to ago(minutes = 1)),
            ),
        )

        storeTest(WaitingState(), logic()) {
            skipAll()
            assertEquals(listOf(OtStateKind.Seen, OtStateKind.Done), state.finished.map { row -> row.kind })

            send(WaitingIntent.DoneAll)
            skipAll()

            assertEquals(emptyList(), state.finished.toList())
            assertEquals(listOf("mac|c"), state.later.map { row -> row.key })
        }
    }

    @Test
    fun `an agent with nothing to answer here is a row, the one that asks before the one that failed`() = runTest {
        askSharedRepository.asks.value = listOf(ask(id = "q", sessionId = "card"))
        sessionSharedRepository.sessions.value = listOf(
            session(id = "failed", state = SessionState.Failed),
            session(id = "asks", state = SessionState.Asks),
            session(id = "card", state = SessionState.Permission),
            session(id = "works", state = SessionState.Working),
            session(id = "child", state = SessionState.Failed, parentId = "works"),
        )

        storeTest(WaitingState(), logic()) {
            skipAll()

            assertEquals(listOf("q"), state.asks.map { ask -> ask.id })
            assertEquals(listOf("mac|asks", "mac|failed"), state.needs.map { row -> row.key })
            assertEquals(listOf(false, false), state.needs.map { row -> row.canBeDone })
        }
    }

    @Test
    fun `what is put off waits behind the rest, its question with it, until it is taken back`() = runTest {
        askSharedRepository.asks.value = listOf(ask(id = "q", sessionId = "a"))
        sessionSharedRepository.sessions.value = listOf(session(id = "a", state = SessionState.Permission))

        storeTest(WaitingState(), logic()) {
            skipAll()
            send(WaitingIntent.Later(key = "mac|a", isLater = true))
            skipAll()
            assertEquals(emptyList(), state.asks.toList())
            assertEquals(listOf(OtStateKind.Later), state.later.map { row -> row.kind })

            send(WaitingIntent.Later(key = "mac|a", isLater = false))
            skipAll()
            assertEquals(listOf("q"), state.asks.map { ask -> ask.id })
            assertEquals(emptyList(), state.later.toList())
        }
    }
}
