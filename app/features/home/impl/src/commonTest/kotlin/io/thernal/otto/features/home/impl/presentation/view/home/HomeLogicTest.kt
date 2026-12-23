package io.thernal.otto.features.home.impl.presentation.view.home

import io.thernal.otto.core.storage.testing.FakeKeyValueStore
import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.home.impl.FakeAskSharedRepository
import io.thernal.otto.features.home.impl.FakeSessionSharedRepository
import io.thernal.otto.features.home.impl.FakeWaitingMarkRepository
import io.thernal.otto.features.home.impl.HomeFixtures.ago
import io.thernal.otto.features.home.impl.HomeFixtures.ask
import io.thernal.otto.features.home.impl.HomeFixtures.session
import io.thernal.otto.features.home.impl.data.repository.HomeRepositoryImpl
import io.thernal.otto.features.home.impl.presentation.navigation.HomeRoute
import io.thernal.otto.features.home.impl.presentation.view.home.contract.HomeIntent
import io.thernal.otto.features.home.impl.presentation.view.home.contract.HomeState
import io.thernal.otto.features.home.impl.presentation.view.home.model.HomeTab
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.api.domain.model.WaitingMark
import io.thernal.otto.features.sessions.api.domain.model.WaitingMarks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.test.runTest

class HomeLogicTest {
    private val homeRepository = HomeRepositoryImpl(keyValueStore = FakeKeyValueStore())
    private val askSharedRepository = FakeAskSharedRepository()
    private val sessionSharedRepository = FakeSessionSharedRepository()
    private val waitingMarkRepository = FakeWaitingMarkRepository()

    private fun logic(): HomeLogic {
        return HomeLogic(
            homeRepository = homeRepository,
            askSharedRepository = askSharedRepository,
            sessionSharedRepository = sessionSharedRepository,
            waitingMarkRepository = waitingMarkRepository,
        )
    }

    @Test
    fun `the first run opens on Otto over Projects`() = runTest {
        storeTest(HomeState(), logic()) {
            skipAll()

            assertEquals(persistentListOf(HomeRoute.Projects, HomeRoute.Otto), state.stack)
        }
    }

    @Test
    fun `every later run opens on Projects`() = runTest {
        homeRepository.setOpened()

        storeTest(HomeState(), logic()) {
            skipAll()

            assertEquals(persistentListOf(HomeRoute.Projects), state.stack)
        }
    }

    @Test
    fun `a chosen place stands over Projects, and a page over the place`() = runTest {
        homeRepository.setOpened()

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

            assertEquals(3, state.waiting)
            assertEquals(2, state.asks)
        }
    }
}
