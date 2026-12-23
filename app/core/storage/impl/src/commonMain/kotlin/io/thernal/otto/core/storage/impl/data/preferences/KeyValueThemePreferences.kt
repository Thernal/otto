package io.thernal.otto.core.storage.impl.data.preferences

import io.thernal.otto.core.storage.api.data.KeyValueStore
import io.thernal.otto.core.storage.api.data.ThemeMode
import io.thernal.otto.core.storage.api.data.ThemePreferences
import io.thernal.otto.core.storage.api.data.ThemeSettings
import io.thernal.otto.core.storage.api.data.stringKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** [ThemePreferences] over any [KeyValueStore] — DataStore on the phone. */
class KeyValueThemePreferences(
    private val store: KeyValueStore,
) : ThemePreferences {
    override fun observe(): Flow<ThemeSettings> {
        return store.observe(ModeKey)
            .map { mode -> ThemeSettings(mode = ThemeMode.entries.firstOrNull { it.name == mode } ?: ThemeMode.System) }
            .distinctUntilChanged()
    }

    override suspend fun setMode(mode: ThemeMode) {
        store.set(ModeKey, mode.name)
    }

    private companion object {
        val ModeKey = stringKey("theme_mode")
    }
}
