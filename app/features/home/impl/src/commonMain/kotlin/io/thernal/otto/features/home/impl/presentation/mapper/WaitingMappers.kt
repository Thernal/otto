package io.thernal.otto.features.home.impl.presentation.mapper

import io.thernal.otto.features.asks.api.domain.model.Ask
import io.thernal.otto.features.home.impl.presentation.model.WaitingAgents
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.api.domain.model.WaitingMark
import io.thernal.otto.features.sessions.api.domain.model.WaitingMarks

/**
 * What waits on the owner, by what they have done with it: an agent put off waits behind the rest, one that finished
 * waits until the owner says done, opened or not.
 */
internal fun List<LiveSession>.toWaitingAgents(
    asks: List<Ask>,
    marks: WaitingMarks,
): WaitingAgents {
    val agents = filter { session -> session.parentId == null && session.isWaiting() }
    val (later, now) = agents.partition { session -> marks.has(mark = WaitingMark.Later, session = session) }
    val laterKeys = later.map { session -> session.key }.toSet()
    val shownAsks = asks.filter { ask -> ask.sessionKey() !in laterKeys }
    val asking = shownAsks.map { ask -> ask.sessionKey() }.toSet()
    val (finished, needs) = now.partition { session -> session.state == SessionState.Done }
    return WaitingAgents(
        asks = shownAsks,
        needs = needs
            .filter { session -> session.key !in asking }
            .sortedWith(
                compareBy({ session -> session.state.toStateKind().ordinal }, { session -> session.waitsSince }),
            ),
        finished = finished
            .filterNot { session -> marks.has(mark = WaitingMark.Done, session = session) }
            .sortedByDescending { session -> session.waitsSince },
        later = later
            .filterNot { session ->
                session.state == SessionState.Done && marks.has(mark = WaitingMark.Done, session = session)
            }
            .sortedByDescending { session -> session.waitsSince },
    )
}

/** It asks, failed or finished: its turn is the owner's. */
internal fun LiveSession.isWaiting(): Boolean {
    return when (state) {
        SessionState.Permission,
        SessionState.Asks,
        SessionState.Stuck,
        SessionState.Failed,
        SessionState.Done,
        -> true

        SessionState.Working, SessionState.Pending, SessionState.Idle -> false
    }
}

private fun Ask.sessionKey(): String {
    return "$macId|$sessionId"
}
