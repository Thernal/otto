package io.thernal.otto.desktop.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The owner's choices as state the window reads; every change is written to the [store] at once. */
class DeskPreferences(private val store: SettingsStore) {
    var settings: DeskSettings by mutableStateOf(store.load())
        private set

    /** Sets [change] on the choices and keeps them. */
    fun update(change: DeskSettings.() -> DeskSettings) {
        val next = settings.change()
        settings = next
        store.save(next)
    }
}
