package io.thernal.otto.core.storage.impl.data.preferences

import io.thernal.otto.core.storage.api.data.SoundInput
import io.thernal.otto.core.storage.api.data.SoundSettings
import io.thernal.otto.core.storage.testing.FakeKeyValueStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class KeyValueSoundPreferencesTest {
    private val preferences = KeyValueSoundPreferences(FakeKeyValueStore())

    @Test
    fun `nothing stored gives dictation in Azerbaijani and the computer's voice`() = runTest {
        assertEquals(SoundSettings(SoundInput.Dictation, "az-AZ", ""), preferences.observe().first())
    }

    @Test
    fun `the input is kept and read back`() = runTest {
        preferences.setInput(SoundInput.Recording)
        assertEquals(SoundInput.Recording, preferences.observe().first().input)
    }

    @Test
    fun `the language is kept and a blank one puts the default back`() = runTest {
        preferences.setLanguage(" en-US ")
        assertEquals("en-US", preferences.observe().first().language)
        preferences.setLanguage("  ")
        assertEquals("az-AZ", preferences.observe().first().language)
    }

    @Test
    fun `the voice is kept and read back`() = runTest {
        preferences.setVoice("az-AZ-BanuNeural")
        assertEquals("az-AZ-BanuNeural", preferences.observe().first().voice)
    }
}
