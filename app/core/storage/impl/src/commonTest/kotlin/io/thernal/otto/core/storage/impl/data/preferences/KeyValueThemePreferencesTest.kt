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
    fun `nothing stored gives system mode and the yellow signal`() = runTest {
        assertEquals(ThemeSettings(mode = ThemeMode.System, accentHue = 96), preferences.observe().first())
    }

    @Test
    fun `a choice is kept and a hue wraps into 0 to 359`() = runTest {
        preferences.setMode(ThemeMode.Dark)
        preferences.setAccentHue(-30)
        assertEquals(ThemeSettings(mode = ThemeMode.Dark, accentHue = 330), preferences.observe().first())
    }
}
