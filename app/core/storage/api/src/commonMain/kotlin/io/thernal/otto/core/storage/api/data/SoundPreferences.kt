package io.thernal.otto.core.storage.api.data

import kotlinx.coroutines.flow.Flow

/** The owner's sound choices, kept on the device: [observe] them to use, set one to change it. */
interface SoundPreferences {
    /** The current choices, then every change. */
    fun observe(): Flow<SoundSettings>

    suspend fun setInput(input: SoundInput)

    /** A BCP 47 tag; a blank one puts the default back. */
    suspend fun setLanguage(language: String)

    /** The voice's id; blank is the computer's own. */
    suspend fun setVoice(voice: String)
}
