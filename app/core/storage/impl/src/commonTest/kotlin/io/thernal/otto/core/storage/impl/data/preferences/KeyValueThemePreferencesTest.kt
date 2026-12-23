package io.thernal.otto.core.storage.impl.data.preferences

import io.thernal.otto.core.storage.api.data.ThemeMode
import io.thernal.otto.core.storage.api.data.ThemeSettings
import io.thernal.otto.core.storage.testing.FakeKeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class KeyValueThemePreferencesTest {
    private val preferences = KeyValueThemePreferences(FakeKeyValueStore())

    @Test
    fun `nothing stored gives system mode`() = runTest {
        assertEquals(ThemeSettings(mode = ThemeMode.System), preferences.observe().first())
    }

    @Test
    fun `a choice is kept`() = runTest {
        preferences.setMode(ThemeMode.Dark)
        assertEquals(ThemeSettings(mode = ThemeMode.Dark), preferences.observe().first())
    }
}
