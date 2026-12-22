package io.thernal.otto.core.storage.impl.data.preferences

import io.thernal.otto.core.storage.api.data.KeyValueStore
import io.thernal.otto.core.storage.api.data.SoundInput
import io.thernal.otto.core.storage.api.data.SoundPreferences
import io.thernal.otto.core.storage.api.data.SoundSettings
import io.thernal.otto.core.storage.api.data.stringKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** [SoundPreferences] over any [KeyValueStore] — DataStore on the phone. */
class KeyValueSoundPreferences(
    private val store: KeyValueStore,
) : SoundPreferences {
    override fun observe(): Flow<SoundSettings> {
        return combine(store.observe(InputKey), store.observe(LanguageKey), store.observe(VoiceKey)) { input, language, voice ->
            SoundSettings(
                input = SoundInput.entries.firstOrNull { it.name == input } ?: SoundInput.Dictation,
                language = language?.takeIf(String::isNotBlank) ?: SoundSettings.DEFAULT_LANGUAGE,
                voice = voice ?: SoundSettings.DEFAULT_VOICE,
            )
        }.distinctUntilChanged()
    }

    override suspend fun setInput(input: SoundInput) {
        store.set(InputKey, input.name)
    }

    override suspend fun setLanguage(language: String) {
        store.set(LanguageKey, language.trim())
    }

    override suspend fun setVoice(voice: String) {
        store.set(VoiceKey, voice.trim())
    }

    private companion object {
        val InputKey = stringKey("sound_input")
        val LanguageKey = stringKey("sound_language")
        val VoiceKey = stringKey("sound_voice")
    }
}
