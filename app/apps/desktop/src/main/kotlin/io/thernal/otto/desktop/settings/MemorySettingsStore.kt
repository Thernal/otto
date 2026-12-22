package io.thernal.otto.desktop.settings

/** A store in memory: the tests', and the renders'. */
class MemorySettingsStore(private var settings: DeskSettings = DeskSettings()) : SettingsStore {
    override fun load(): DeskSettings = settings

    override fun save(settings: DeskSettings) {
        this.settings = settings
    }
}
