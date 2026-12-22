package io.thernal.otto.features.sessions.impl.presentation.view.load

import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.observe
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.presentation.view.load.contract.LoadIntent
import io.thernal.otto.features.sessions.impl.presentation.view.load.contract.LoadState
import io.thernal.otto.features.sessions.impl.presentation.view.load.mapper.toLoadState
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadReport
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.TimeZone

/**
 * Read again once a minute too, so a window that resets and a computer that goes quiet show while it is open. It
 * opens on the computer [macId] and shows another once chosen.
 */
internal class LoadLogic(
    macId: String?,
    private val sessionRepository: SessionRepository,
    private val clock: Clock = Clock.System,
    private val timeZone: () -> TimeZone = TimeZone::currentSystemDefault,
) : Logic<LoadState, LoadIntent, Nothing> {
    private typealias Scope = StoreScope<LoadState, Nothing>

    private val chosen = MutableStateFlow(macId)

    /** Why the last agreement was not made, kept as the report changes. */
    private var agreeProblem: String? = null

    override fun Scope.onStart() {
        val report = combine(
            sessionRepository.sessions(),
            sessionRepository.macs(),
            sessionRepository.accounts(),
            sessionRepository.limits(),
            sessionRepository.loads(),
            ::LoadReport,
        ).combine(sessionRepository.agreements()) { reported, agreements -> reported.copy(agreements = agreements) }
        observe(combine(report, minutes(), chosen, ::Triple)) { (reported, now, macId) ->
            val next = reported.toLoadState(now = now, timeZone = timeZone(), chosen = macId)
            setState { next.copy(agreeProblem = agreeProblem) }
        }
    }

    override fun Scope.onIntent(intent: LoadIntent) {
        when (intent) {
            is LoadIntent.Choose -> chosen.value = intent.macId
            is LoadIntent.Agree -> agree(topic = intent.topic, on = intent.on)
        }
    }

    /** Sent through the computer shown (else any online): its daemon writes the agreement, and the list follows it. */
    private fun Scope.agree(
        topic: String,
        on: String,
    ) {
        val via = state.agreeVia ?: return
        launch {
            val result = safeCall { sessionRepository.agree(macId = via, topic = topic, on = on) }
            agreeProblem = result.exceptionOrNull()?.message
            setState { copy(agreeProblem = agreeProblem) }
        }
    }

    private fun minutes(): Flow<Instant> {
        return flow {
            while (true) {
                emit(clock.now())
                delay(1.minutes)
            }
        }
    }
}
