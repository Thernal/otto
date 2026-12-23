package io.thernal.otto.features.home.impl

import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.WaitingMark
import io.thernal.otto.features.sessions.api.domain.model.WaitingMarks
import io.thernal.otto.features.sessions.api.domain.repository.WaitingMarkRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeWaitingMarkRepository : WaitingMarkRepository {
    val marks = MutableStateFlow(WaitingMarks())

    override fun marks(): Flow<WaitingMarks> = marks

    override suspend fun mark(
        mark: WaitingMark,
        sessions: List<LiveSession>,
        live: List<LiveSession>,
    ) {
        change(mark) { left -> left + sessions.map { session -> session.key to session.waitsSince } }
    }

    override suspend fun unmark(
        mark: WaitingMark,
        session: LiveSession,
    ) {
        change(mark) { left -> left - session.key }
    }

    private fun change(
        mark: WaitingMark,
        next: (Map<String, Long>) -> Map<String, Long>,
    ) {
        val all = marks.value.marks
        marks.value = WaitingMarks(marks = all + (mark to next(all[mark].orEmpty())))
    }
}
