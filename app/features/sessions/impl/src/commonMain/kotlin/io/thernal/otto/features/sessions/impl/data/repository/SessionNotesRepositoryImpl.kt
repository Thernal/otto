package io.thernal.otto.features.sessions.impl.data.repository

import io.thernal.otto.features.sessions.impl.domain.model.SessionNotes
import io.thernal.otto.features.sessions.impl.domain.repository.SessionNotesRepository

/** In memory: the comments outlive their screen, not the app. */
class SessionNotesRepositoryImpl : SessionNotesRepository {
    private val kept = mutableMapOf<Pair<String, String>, SessionNotes>()

    override fun notes(
        macId: String,
        sessionId: String,
    ): SessionNotes {
        return kept[macId to sessionId] ?: SessionNotes.Empty
    }

    override fun keep(
        macId: String,
        sessionId: String,
        notes: SessionNotes,
    ) {
        kept[macId to sessionId] = notes
    }
}
