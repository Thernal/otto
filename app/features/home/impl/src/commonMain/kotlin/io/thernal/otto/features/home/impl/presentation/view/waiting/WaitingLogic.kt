package io.thernal.otto.features.home.impl.presentation.view.waiting

import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.observe
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.features.asks.api.domain.model.AskDecision
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository
import io.thernal.otto.features.home.impl.domain.repository.NameRepository
import io.thernal.otto.features.home.impl.presentation.mapper.ticks
import io.thernal.otto.features.home.impl.presentation.mapper.toWaitingAgents
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingIntent
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingState
import io.thernal.otto.features.home.impl.presentation.view.waiting.mapper.toWaitingFiles
import io.thernal.otto.features.home.impl.presentation.view.waiting.mapper.toWaitingRequests
import io.thernal.otto.features.home.impl.presentation.view.waiting.mapper.toWaitingState
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingReply
import io.thernal.otto.features.otto.api.domain.repository.OttoSharedRepository
import io.thernal.otto.features.people.api.domain.repository.PeopleSharedRepository
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.WaitingMark
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.WaitingMarkRepository
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update

/**
 * What waits on the owner: every computer's asks, answered here, the agents that need them at their terminal, and what
 * finished, kept until the owner says done or puts it off, and the files handed over — on this phone, which keeps those marks.
 */
internal class WaitingLogic(
    private val askSharedRepository: AskSharedRepository,
    private val sessionSharedRepository: SessionSharedRepository,
    private val waitingMarkRepository: WaitingMarkRepository,
    private val ottoSharedRepository: OttoSharedRepository,
    private val peopleSharedRepository: PeopleSharedRepository,
    private val nameRepository: NameRepository,
    private val ticks: Flow<Instant> = ticks(clock = Clock.System),
) : Logic<WaitingState, WaitingIntent, Nothing> {
    private typealias Scope = StoreScope<WaitingState, Nothing>

    private val sending = MutableStateFlow<List<String>>(emptyList())

    /** Every agent, as last heard: a mark is left on what waits now, and kept only while its agent lives. */
    private var live: List<LiveSession> = emptyList()

    override fun Scope.onStart() {
        val waiting = combine(
            askSharedRepository.asks(),
            sessionSharedRepository.sessions(),
            waitingMarkRepository.marks(),
            ticks,
            sending,
        ) { asks, sessions, marks, now, busy ->
            live = sessions
            toWaitingState(
                waiting = sessions.toWaitingAgents(asks = asks, marks = marks),
                sessions = sessions,
                marks = marks,
                now = now,
                sending = busy,
            )
        }
        observe(waiting) { next -> setState { next.copy(files = files, requests = requests) } }
        observe(combine(ottoSharedRepository.unopenedFiles(), ticks, ::Pair)) { (files, now) ->
            setState { copy(files = files.toWaitingFiles(now = now)) }
        }
        observe(combine(peopleSharedRepository.requests(), ticks, ::Pair)) { (requests, now) ->
            setState { copy(requests = requests.toWaitingRequests(now = now)) }
        }
    }

    override fun Scope.onIntent(intent: WaitingIntent) {
        when (intent) {
            is WaitingIntent.Answer -> answer(askId = intent.askId, reply = intent.reply)

            is WaitingIntent.Done -> mark(mark = WaitingMark.Done, keys = setOf(intent.key))

            WaitingIntent.DoneAll -> mark(mark = WaitingMark.Done, keys = state.finished.map { row -> row.key }.toSet())

            is WaitingIntent.Later -> if (intent.isLater) {
                mark(mark = WaitingMark.Later, keys = setOf(intent.key))
            } else {
                unmark(mark = WaitingMark.Later, key = intent.key)
            }

            is WaitingIntent.Name -> name(key = intent.key, name = intent.name)
        }
    }

    private fun Scope.mark(
        mark: WaitingMark,
        keys: Set<String>,
    ) {
        val sessions = live.filter { session -> session.key in keys }
        launch { val _ = safeCall { waitingMarkRepository.mark(mark = mark, sessions = sessions, live = live) } }
    }

    private fun Scope.unmark(
        mark: WaitingMark,
        key: String,
    ) {
        val session = live.firstOrNull { session -> session.key == key } ?: return
        launch { val _ = safeCall { waitingMarkRepository.unmark(mark = mark, session = session) } }
    }

    /** One its computer did not take stays as it was, and the owner tries again. */
    private fun Scope.name(
        key: String,
        name: String,
    ) {
        val session = live.firstOrNull { session -> session.key == key } ?: return
        launch {
            val _ = safeCall { nameRepository.nameAgent(macId = session.macId, sessionId = session.id, name = name) }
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
