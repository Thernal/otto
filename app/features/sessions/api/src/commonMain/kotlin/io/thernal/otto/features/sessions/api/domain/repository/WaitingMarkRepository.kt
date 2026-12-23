package io.thernal.otto.features.sessions.api.domain.repository

import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.WaitingMark
import io.thernal.otto.features.sessions.api.domain.model.WaitingMarks
import kotlinx.coroutines.flow.Flow

/** What the owner did with the agents that wait on them, kept on this phone. */
interface WaitingMarkRepository {
    fun marks(): Flow<WaitingMarks>

    /** Leaves [mark] on [sessions] as they wait now; only the marks of the agents in [live] are kept. */
    suspend fun mark(
        mark: WaitingMark,
        sessions: List<LiveSession>,
        live: List<LiveSession>,
    )

    suspend fun unmark(
        mark: WaitingMark,
        session: LiveSession,
    )
}
