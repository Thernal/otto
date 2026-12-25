package io.thernal.otto.features.sessions.impl.domain.repository

import io.thernal.otto.features.sessions.impl.domain.model.SessionNotes

/** The comments on what the agents said, while the app runs: they wait for the owner to come back to the terminal. */
interface SessionNotesRepository {
    fun notes(
        macId: String,
        sessionId: String,
    ): SessionNotes

    fun keep(
        macId: String,
        sessionId: String,
        notes: SessionNotes,
    )
}
