package io.thernal.otto.features.sessions.impl.domain.repository

/**
 * The words typed and not sent, by where they were typed — an agent's chat, a new agent's — kept while the app lives:
 * a screen left and opened again finds them. Sending empties them.
 */
interface DraftRepository {
    /** What waits at [key]; empty when nothing does. */
    fun draft(key: String): String

    /** Keeps [text] at [key]; an empty one is forgotten. */
    fun setDraft(
        key: String,
        text: String,
    )
}
