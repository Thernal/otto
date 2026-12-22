package io.thernal.otto.features.home.impl.presentation.mapper

import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.SessionState

/** An agent's key where the phone keeps what it has seen: `macId|sessionId`. */
internal fun LiveSession.seenKey(): String {
    return "$macId|$id"
}

/** The agents whose finished turn waits for a look: done, and not seen since that turn ended; the latest first. */
internal fun List<LiveSession>.waitingLooks(seen: Map<String, Long>): List<LiveSession> {
    return filter { session ->
        val at = session.finishedAt
        val seenAt = seen[session.seenKey()] ?: 0L
        session.parentId == null && session.state == SessionState.Done && at != null && seenAt < at
    }.sortedByDescending { session -> session.finishedAt }
}
