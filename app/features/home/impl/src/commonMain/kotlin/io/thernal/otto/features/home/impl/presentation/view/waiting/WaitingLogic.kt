package io.thernal.otto.features.home.impl.presentation.view.waiting

import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.observe
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.features.asks.api.domain.model.AskDecision
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository
import io.thernal.otto.features.home.impl.presentation.mapper.seenKey
import io.thernal.otto.features.home.impl.presentation.mapper.ticks
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingIntent
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingState
import io.thernal.otto.features.home.impl.presentation.view.waiting.mapper.toWaitingState
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingReply
import io.thernal.otto.features.sessions.api.domain.repository.FinishedSeenRepository
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update

/**
 * What waits on the owner: every computer's asks, answered here, and the finished agents, kept until the owner says
 * done — on this phone, where the agents' finished turns are marked seen.
 */
internal class WaitingLogic(
    private val askSharedRepository: AskSharedRepository,
    private val sessionSharedRepository: SessionSharedRepository,
    private val finishedSeenRepository: FinishedSeenRepository,
    private val ticks: Flow<Instant> = ticks(clock = Clock.System),
) : Logic<WaitingState, WaitingIntent, Nothing> {
    private typealias Scope = StoreScope<WaitingState, Nothing>

    private val sending = MutableStateFlow<List<String>>(emptyList())

    /** Every live agent's key: a seen mark is kept only for them. */
    private var live: Set<String> = emptySet()

    override fun Scope.onStart() {
        val waiting = combine(
            askSharedRepository.asks(),
            sessionSharedRepository.sessions(),
            finishedSeenRepository.seen(),
            ticks,
            sending,
        ) { asks, sessions, seen, now, busy ->
            live = sessions.map { session -> session.seenKey() }.toSet()
            toWaitingState(asks = asks, sessions = sessions, seen = seen, now = now, sending = busy)
        }
        observe(waiting) { next -> setState { next } }
    }

    override fun Scope.onIntent(intent: WaitingIntent) {
        when (intent) {
            is WaitingIntent.Answer -> answer(askId = intent.askId, reply = intent.reply)

            is WaitingIntent.Done -> launch {
                val _ = safeCall { finishedSeenRepository.see(key = intent.key, at = intent.finishedAt, live = live) }
            }
        }
    }

    private fun Scope.answer(
        askId: String,
        reply: WaitingReply,
    ) {
        if (askId in sending.value) {
            return
        }
        sending.update { busy -> busy + askId }
        launch {
            // A failed answer leaves the card as it was: the keys come back, and the owner tries again.
            val _ = safeCall {
                when (reply) {
                    is WaitingReply.Permit -> askSharedRepository.answer(
                        askId = askId,
                        decision = if (reply.isAllowed) {
                            AskDecision.Allow
                        } else {
                            AskDecision.Deny
                        },
                    )

                    is WaitingReply.Choose -> askSharedRepository.choose(askId = askId, optionId = reply.optionId)

                    WaitingReply.Open -> true
                }
            }
            sending.update { busy -> busy - askId }
        }
    }
}
