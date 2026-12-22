package io.thernal.otto.features.sessions.api.domain.repository

import io.thernal.otto.features.sessions.api.domain.model.Speech
import kotlinx.coroutines.flow.Flow

/** Speech to text on the phone, in Azerbaijani: the owner speaks a message instead of typing it. */
interface SpeechSharedRepository {
    /** Whether the phone has a recognizer at all; without one there is nothing to listen with. */
    val isAvailable: Boolean

    /**
     * What is heard, as it is heard, until a pause ends it with a final [Speech]; cancelling the collection stops
     * the recognizer. Fails when the recognizer does: no speech heard, no network, the microphone taken.
     */
    fun listen(): Flow<Speech>
}
