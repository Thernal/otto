package io.thernal.otto.desktop.settings

/** Where the owner's choices are kept. */
interface SettingsStore {
    fun load(): DeskSettings

    fun save(settings: DeskSettings)
}
