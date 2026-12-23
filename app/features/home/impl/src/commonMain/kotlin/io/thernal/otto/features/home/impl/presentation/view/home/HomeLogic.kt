package io.thernal.otto.features.home.impl.presentation.view.home

import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.observe
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository
import io.thernal.otto.features.home.impl.domain.repository.HomeRepository
import io.thernal.otto.features.home.impl.presentation.mapper.toWaitingAgents
import io.thernal.otto.features.home.impl.presentation.view.home.contract.HomeIntent
import io.thernal.otto.features.home.impl.presentation.view.home.contract.HomeState
import io.thernal.otto.features.home.impl.presentation.view.home.mapper.toHomeStack
import io.thernal.otto.features.home.impl.presentation.view.home.model.HomeTab
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.WaitingMarkRepository
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.combine

/** The places and Waiting's count. The very first run opens on Otto, every one after it on Projects. */
internal class HomeLogic(
    private val homeRepository: HomeRepository,
    private val askSharedRepository: AskSharedRepository,
    private val sessionSharedRepository: SessionSharedRepository,
    private val waitingMarkRepository: WaitingMarkRepository,
) : Logic<HomeState, HomeIntent, Nothing> {
    private typealias Scope = StoreScope<HomeState, Nothing>

    override fun Scope.onStart() {
        launch { openOnOttoTheFirstTime() }
        val waiting = combine(
            askSharedRepository.asks(),
            sessionSharedRepository.sessions(),
            waitingMarkRepository.marks(),
        ) { asks, sessions, marks -> sessions.toWaitingAgents(asks = asks, marks = marks) }
        observe(waiting) { agents ->
            val asks = agents.asks.size + agents.needs.size
            setState { copy(waiting = asks + agents.finished.size, asks = asks) }
        }
    }

    override fun Scope.onIntent(intent: HomeIntent) {
        when (intent) {
            is HomeIntent.Select -> setState { copy(stack = intent.tab.toHomeStack()) }
            is HomeIntent.Open -> setState { copy(stack = (stack + intent.route).toImmutableList()) }
            is HomeIntent.ChangeStack -> setState { copy(stack = intent.stack) }
        }
    }

    private suspend fun Scope.openOnOttoTheFirstTime() {
        if (homeRepository.isOpenedBefore()) {
            return
        }
        setState { copy(stack = HomeTab.Otto.toHomeStack()) }
        homeRepository.setOpened()
    }
}
