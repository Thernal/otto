package io.thernal.otto.desktop.settings

import io.thernal.otto.core.daemon.OttoInstance
import java.util.prefs.Preferences

/** The choices in the user's preferences of this app, never under the daemon's `~/.config/otto`. */
class PrefsSettingsStore(
    private val node: Preferences = Preferences.userRoot().node(NODE),
) : SettingsStore {
    override fun load(): DeskSettings {
        val defaults = DeskSettings()
        return runCatching {
            DeskSettings(
                theme = node.get(THEME, null)?.let { name -> ThemeChoice.entries.firstOrNull { it.name == name } }
                    ?: defaults.theme,
                isWelcomed = node.getBoolean(WELCOMED, defaults.isWelcomed),
            )
        }.getOrDefault(defaults)
    }

    override fun save(settings: DeskSettings) {
        runCatching {
            node.put(THEME, settings.theme.name)
            node.putBoolean(WELCOMED, settings.isWelcomed)
            node.flush()
        }
    }

    private companion object {
        val NODE = "io/thernal/${OttoInstance.current.ownName}/desktop/settings"
        const val THEME = "theme"
        const val WELCOMED = "welcomed"
    }
}
