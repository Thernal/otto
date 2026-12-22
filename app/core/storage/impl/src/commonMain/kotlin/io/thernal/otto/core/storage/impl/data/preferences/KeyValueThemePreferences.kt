package io.thernal.otto.core.storage.impl.data.preferences

import io.thernal.otto.core.storage.api.data.KeyValueStore
import io.thernal.otto.core.storage.api.data.ThemeMode
import io.thernal.otto.core.storage.api.data.ThemePreferences
import io.thernal.otto.core.storage.api.data.ThemeSettings
import io.thernal.otto.core.storage.api.data.intKey
import io.thernal.otto.core.storage.api.data.stringKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** [ThemePreferences] over any [KeyValueStore] — DataStore on the phone. */
class KeyValueThemePreferences(
    private val store: KeyValueStore,
) : ThemePreferences {
    override fun observe(): Flow<ThemeSettings> {
        return combine(store.observe(ModeKey), store.observe(AccentHueKey)) { mode, hue ->
            ThemeSettings(
                mode = ThemeMode.entries.firstOrNull { it.name == mode } ?: ThemeMode.System,
                accentHue = hue?.mod(FULL_TURN) ?: ThemeSettings.DEFAULT_ACCENT_HUE,
            )
        }.distinctUntilChanged()
    }

    override suspend fun setMode(mode: ThemeMode) {
        store.set(ModeKey, mode.name)
    }

    override suspend fun setAccentHue(hue: Int) {
        store.set(AccentHueKey, hue.mod(FULL_TURN))
    }

    private companion object {
        val ModeKey = stringKey("theme_mode")
        val AccentHueKey = intKey("theme_accent_hue")
        const val FULL_TURN = 360
    }
}
