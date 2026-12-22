package io.thernal.otto.features.home.impl.presentation.view.numbers

import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.observe
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.features.home.impl.presentation.mapper.ticks
import io.thernal.otto.features.home.impl.presentation.view.numbers.contract.NumbersState
import io.thernal.otto.features.home.impl.presentation.view.numbers.mapper.toNumbersState
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.datetime.TimeZone

/** What every computer holds and what every account has used, as its daemon last said. */
internal class NumbersLogic(
    private val sessionSharedRepository: SessionSharedRepository,
    private val timeZone: () -> TimeZone = TimeZone::currentSystemDefault,
    private val ticks: Flow<Instant> = ticks(clock = Clock.System),
) : Logic<NumbersState, Nothing, Nothing> {
    private typealias Scope = StoreScope<NumbersState, Nothing>

    override fun Scope.onStart() {
        val computers = combine(
            sessionSharedRepository.macs(),
            sessionSharedRepository.loads(),
            sessionSharedRepository.resources(),
            ::Triple,
        )
        val accounts = combine(sessionSharedRepository.accounts(), sessionSharedRepository.limits(), ::Pair)
        observe(combine(computers, accounts, ticks, ::Triple)) { (machines, used, now) ->
            val (macs, loads, resources) = machines
            val (all, limits) = used
            setState {
                toNumbersState(
                    macs = macs,
                    loads = loads,
                    resources = resources,
                    accounts = all,
                    limits = limits,
                    now = now,
                    zone = timeZone(),
                )
            }
        }
    }

    override fun Scope.onIntent(intent: Nothing) = Unit
}
