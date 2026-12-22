package io.thernal.otto.desktop.settings

import io.thernal.otto.desktop.desk.DeskPermissionMode
import java.util.prefs.Preferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsStoreTest {
    private fun store(): PrefsSettingsStore {
        val node = Preferences.userRoot().node("otto-test/${System.nanoTime()}")
        return PrefsSettingsStore(node)
    }

    @Test
    fun `nothing chosen reads the defaults`() {
        val settings = store().load()
        assertEquals(DeskSettings(), settings)
        assertEquals(ThemeChoice.System, settings.theme)
        assertFalse(settings.isWelcomed)
    }

    @Test
    fun `each choice is stored and read back`() {
        val store = store()
        listOf(
            DeskSettings(theme = ThemeChoice.Dark),
            DeskSettings(accentHue = 123),
            DeskSettings(microphone = "Built-in Microphone"),
            DeskSettings(speaker = "Built-in Output"),
            DeskSettings(language = "tr-TR"),
            DeskSettings(voice = "az-AZ-BanuNeural"),
            DeskSettings(isWelcomed = true),
            DeskSettings(permissionMode = DeskPermissionMode.Plan),
        ).forEach { settings ->
            store.save(settings)
            assertEquals(settings, store.load())
        }
    }

    @Test
    fun `a hue outside the wheel is brought back into it`() {
        val store = store()
        store.save(DeskSettings(accentHue = 900))
        assertEquals(359, store.load().accentHue)
    }

    @Test
    fun `the first open is remembered across starts`() {
        val store = MemorySettingsStore()
        DeskPreferences(store).update { copy(isWelcomed = true) }
        assertTrue(DeskPreferences(store).settings.isWelcomed)
    }

    @Test
    fun `a change is kept at once`() {
        val store = MemorySettingsStore()
        val preferences = DeskPreferences(store)
        preferences.update { copy(accentHue = 55, theme = ThemeChoice.Light) }
        assertEquals(DeskSettings(accentHue = 55, theme = ThemeChoice.Light), store.load())
        assertEquals(store.load(), preferences.settings)
    }
}
