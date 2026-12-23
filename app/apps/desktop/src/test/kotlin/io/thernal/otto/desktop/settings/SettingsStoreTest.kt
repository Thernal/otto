package io.thernal.otto.desktop.settings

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
            DeskSettings(isWelcomed = true),
        ).forEach { settings ->
            store.save(settings)
            assertEquals(settings, store.load())
        }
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
        preferences.update { copy(theme = ThemeChoice.Light) }
        assertEquals(DeskSettings(theme = ThemeChoice.Light), store.load())
        assertEquals(store.load(), preferences.settings)
    }
}
