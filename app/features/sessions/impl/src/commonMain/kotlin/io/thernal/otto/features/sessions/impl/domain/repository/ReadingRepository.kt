package io.thernal.otto.features.sessions.impl.domain.repository

import io.thernal.otto.features.sessions.impl.domain.model.SpokenMessage

/** Claude's messages read aloud: the session's Mac says them — Google's voices have no Azerbaijani — the phone plays them. */
interface ReadingRepository {
    /** Whether the phone can play what the Mac says. */
    val isAvailable: Boolean

    /** [messageId] of [sessionId] as the Mac [macId] says it. Throws when it was not sent, or the Mac did not say it. */
    suspend fun speech(
        macId: String,
        sessionId: String,
        messageId: String,
    ): SpokenMessage

    /** Plays [speech] to its end; cancelled, it stops. Throws when the phone cannot play it. */
    suspend fun play(speech: SpokenMessage)
}
