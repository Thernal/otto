package io.thernal.otto.desktop.settings

import io.thernal.otto.core.designsystem.foundation.color.DEFAULT_ACCENT_HUE
import io.thernal.otto.desktop.desk.DeskPermissionMode

/**
 * What the owner chose, kept on this computer: the theme and its colour (an OkLCh hue), the sound devices
 * ([microphone] and [speaker] by name; empty is the system's own), the [language] dictation is written down in and
 * the [voice] that reads aloud (empty is the computer's own), whether the first open ([isWelcomed]) is over, and the
 * [permissionMode] chosen for the last new agent.
 */
data class DeskSettings(
    val theme: ThemeChoice = ThemeChoice.System,
    val accentHue: Int = DEFAULT_ACCENT_HUE,
    val microphone: String = "",
    val speaker: String = "",
    val language: String = LANGUAGES.first(),
    val voice: String = "",
    val isWelcomed: Boolean = false,
    val permissionMode: DeskPermissionMode = DeskPermissionMode.Default,
) {
    companion object {
        /** The languages writing down offers, as BCP 47 tags; the first is the default. */
        val LANGUAGES: List<String> = listOf("az-AZ", "en-US", "tr-TR", "ru-RU")

        /** The voices that read aloud: empty is the computer's own, the others Azure's `az-AZ` voices. */
        val VOICES: List<String> = listOf("", "az-AZ-BabekNeural", "az-AZ-BanuNeural")
    }
}
