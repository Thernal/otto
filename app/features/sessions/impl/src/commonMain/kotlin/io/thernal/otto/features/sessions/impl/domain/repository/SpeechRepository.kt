package io.thernal.otto.features.sessions.impl.domain.repository

import io.thernal.otto.core.storage.api.data.SoundInput
import io.thernal.otto.features.sessions.api.domain.repository.SpeechSharedRepository
import kotlinx.coroutines.flow.Flow

/** The phone's recognizer, and how the owner chose to speak a message to an agent. */
interface SpeechRepository : SpeechSharedRepository {
    /** How the owner chose to speak a message (Settings → Sound → Input), then every change. */
    fun input(): Flow<SoundInput>
}
