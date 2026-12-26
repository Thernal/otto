package io.thernal.otto.features.home.impl.presentation.view.home

import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.observe
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository
import io.thernal.otto.features.home.impl.presentation.mapper.ticks
import io.thernal.otto.features.home.impl.presentation.mapper.toWaitingAgents
import io.thernal.otto.features.home.impl.presentation.view.home.contract.HomeIntent
import io.thernal.otto.features.home.impl.presentation.view.home.contract.HomeState
import io.thernal.otto.features.home.impl.presentation.view.home.mapper.toHomeStack
import io.thernal.otto.features.home.impl.presentation.view.waiting.mapper.asking
import io.thernal.otto.features.home.impl.presentation.view.waiting.mapper.toWaitingFiles
import io.thernal.otto.features.otto.api.domain.repository.OttoSharedRepository
import io.thernal.otto.features.people.api.domain.repository.PeopleSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.WaitingMarkRepository
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** The places and Waiting's count. */
internal class HomeLogic(
    private val askSharedRepository: AskSharedRepository,
    private val sessionSharedRepository: SessionSharedRepository,
    private val waitingMarkRepository: WaitingMarkRepository,
    private val ottoSharedRepository: OttoSharedRepository,
    private val peopleSharedRepository: PeopleSharedRepository,
    private val ticks: Flow<Instant> = ticks(clock = Clock.System),
) : Logic<HomeState, HomeIntent, Nothing> {
    private typealias Scope = StoreScope<HomeState, Nothing>

    override fun Scope.onStart() {
        val waiting = combine(
            askSharedRepository.asks(),
            sessionSharedRepository.sessions(),
            waitingMarkRepository.marks(),
        ) { asks, sessions, marks -> sessions.toWaitingAgents(asks = asks, marks = marks) }
        val files = combine(
            ottoSharedRepository.unopenedFiles(),
            ticks,
        ) { files, now -> files.toWaitingFiles(now).size }
        val requests = peopleSharedRepository.requests().map { requests -> requests.asking().size }
        observe(combine(waiting, files, requests, ::Triple)) { (agents, files, requests) ->
            val asks = agents.asks.size + agents.needs.size + requests
            setState { copy(waiting = asks + agents.finished.size + files, asks = asks) }
        }
    }

    override fun Scope.onIntent(intent: HomeIntent) {
        when (intent) {
            is HomeIntent.Select -> setState { copy(stack = intent.tab.toHomeStack()) }
            is HomeIntent.Open -> setState { copy(stack = (stack + intent.route).toImmutableList()) }
            is HomeIntent.ChangeStack -> setState { copy(stack = intent.stack) }
        }
    }
}
