package io.thernal.otto.features.home.impl.presentation.view.home

import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.home.impl.FakeAskSharedRepository
import io.thernal.otto.features.home.impl.FakeOttoSharedRepository
import io.thernal.otto.features.home.impl.FakePeopleSharedRepository
import io.thernal.otto.features.home.impl.FakeSessionSharedRepository
import io.thernal.otto.features.home.impl.FakeWaitingMarkRepository
import io.thernal.otto.features.home.impl.HomeFixtures.NOW
import io.thernal.otto.features.home.impl.HomeFixtures.ago
import io.thernal.otto.features.home.impl.HomeFixtures.ask
import io.thernal.otto.features.home.impl.HomeFixtures.session
import io.thernal.otto.features.home.impl.presentation.navigation.HomeRoute
import io.thernal.otto.features.home.impl.presentation.view.home.contract.HomeIntent
import io.thernal.otto.features.home.impl.presentation.view.home.contract.HomeState
import io.thernal.otto.features.home.impl.presentation.view.home.model.HomeTab
import io.thernal.otto.features.people.api.domain.model.PersonRequestState
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.api.domain.model.WaitingMark
import io.thernal.otto.features.sessions.api.domain.model.WaitingMarks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

class HomeLogicTest {
    private val askSharedRepository = FakeAskSharedRepository()
    private val sessionSharedRepository = FakeSessionSharedRepository()
    private val waitingMarkRepository = FakeWaitingMarkRepository()
    private val ottoSharedRepository = FakeOttoSharedRepository()
    private val peopleSharedRepository = FakePeopleSharedRepository()

    private fun logic(): HomeLogic {
        return HomeLogic(
            askSharedRepository = askSharedRepository,
            sessionSharedRepository = sessionSharedRepository,
            waitingMarkRepository = waitingMarkRepository,
            ottoSharedRepository = ottoSharedRepository,
            peopleSharedRepository = peopleSharedRepository,
            ticks = flowOf(NOW),
        )
    }

    @Test
    fun `a person who asks is counted among what waits on the owner`() = runTest {
        peopleSharedRepository.ask(id = "r1", state = PersonRequestState.Asks, at = 0)
        peopleSharedRepository.ask(id = "r2", state = PersonRequestState.Running, at = 0, isAlways = true)

        storeTest(HomeState(), logic()) {
            skipAll()

            assertEquals(1, state.waiting)
            assertEquals(1, state.asks)
        }
    }

    @Test
    fun `the app opens on Otto over Projects`() = runTest {
        storeTest(HomeState(), logic()) {
            skipAll()

            assertEquals(persistentListOf(HomeRoute.Projects, HomeRoute.Otto), state.stack)
        }
    }

    @Test
    fun `a chosen place stands over Projects, and a page over the place`() = runTest {
        storeTest(HomeState(), logic()) {
            skipAll()
            send(HomeIntent.Select(tab = HomeTab.Numbers))
            send(HomeIntent.Open(route = HomeRoute.Settings))
            skipAll()
            assertEquals(persistentListOf(HomeRoute.Projects, HomeRoute.Numbers, HomeRoute.Settings), state.stack)

            send(HomeIntent.Select(tab = HomeTab.Projects))
            skipAll()
            assertEquals(persistentListOf(HomeRoute.Projects), state.stack)
        }
    }

    @Test
    fun `Waiting counts what needs the owner and what finished, but neither done nor put off`() = runTest {
        askSharedRepository.asks.value = listOf(ask(id = "q"))
        ottoSharedRepository.hand(id = "report", at = ago(minutes = 1))
        sessionSharedRepository.sessions.value = listOf(
            session(id = "a", state = SessionState.Done, finishedAt = ago(minutes = 2)),
            session(id = "b", state = SessionState.Done, finishedAt = ago(minutes = 3)),
            session(id = "c", state = SessionState.Working),
            session(id = "d", state = SessionState.Failed, since = ago(minutes = 4)),
            session(id = "e", state = SessionState.Failed, since = ago(minutes = 4)),
        )
        waitingMarkRepository.marks.value = WaitingMarks(
            marks = mapOf(
                WaitingMark.Done to mapOf("mac|b" to ago(minutes = 3)),
                WaitingMark.Later to mapOf("mac|d" to ago(minutes = 4)),
            ),
        )

        storeTest(HomeState(), logic()) {
            skipAll()

            assertEquals(4, state.waiting)
            assertEquals(2, state.asks)
        }
    }
}
