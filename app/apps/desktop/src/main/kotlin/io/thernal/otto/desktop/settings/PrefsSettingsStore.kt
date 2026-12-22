package io.thernal.otto.desktop.settings

import io.thernal.otto.desktop.desk.DeskPermissionMode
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
                accentHue = node.getInt(ACCENT, defaults.accentHue).coerceIn(0, MAX_HUE),
                microphone = node.get(MICROPHONE, defaults.microphone),
                speaker = node.get(SPEAKER, defaults.speaker),
                language = node.get(LANGUAGE, defaults.language),
                voice = node.get(VOICE, defaults.voice),
                isWelcomed = node.getBoolean(WELCOMED, defaults.isWelcomed),
                permissionMode = node.get(PERMISSION_MODE, null)
                    ?.let { name -> DeskPermissionMode.entries.firstOrNull { it.name == name } }
                    ?: defaults.permissionMode,
            )
        }.getOrDefault(defaults)
    }

    override fun save(settings: DeskSettings) {
        runCatching {
            node.put(THEME, settings.theme.name)
            node.putInt(ACCENT, settings.accentHue)
            node.put(MICROPHONE, settings.microphone)
            node.put(SPEAKER, settings.speaker)
            node.put(LANGUAGE, settings.language)
            node.put(VOICE, settings.voice)
            node.putBoolean(WELCOMED, settings.isWelcomed)
            node.put(PERMISSION_MODE, settings.permissionMode.name)
            node.flush()
        }
    }

    private companion object {
        const val NODE = "io/thernal/otto/desktop/settings"
        const val THEME = "theme"
        const val ACCENT = "accentHue"
        const val MICROPHONE = "microphone"
        const val SPEAKER = "speaker"
        const val LANGUAGE = "language"
        const val VOICE = "voice"
        const val WELCOMED = "welcomed"
        const val PERMISSION_MODE = "newAgentPermissionMode"
        const val MAX_HUE = 359
    }
}
