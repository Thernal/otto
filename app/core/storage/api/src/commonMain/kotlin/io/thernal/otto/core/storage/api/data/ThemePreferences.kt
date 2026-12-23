package io.thernal.otto.core.storage.api.data

import kotlinx.coroutines.flow.Flow

/**
 * The owner's theme choice, kept on the device: [observe] it to draw, [setMode] to change it.
 * The phone keeps it in DataStore; the desktop app in the platform's own preferences.
 */
interface ThemePreferences {
    /** The current choice, then every change. */
    fun observe(): Flow<ThemeSettings>

    suspend fun setMode(mode: ThemeMode)
}
