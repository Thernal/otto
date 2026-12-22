package io.thernal.otto.core.storage.api.data

/** Light or dark: [System] follows the device. */
enum class ThemeMode { System, Light, Dark }

/** The theme the owner chose: its [mode] and the accent's OkLCh [accentHue] (0..359; the default is yellow, 96). */
data class ThemeSettings(
    val mode: ThemeMode = ThemeMode.System,
    val accentHue: Int = DEFAULT_ACCENT_HUE,
) {
    companion object {
        const val DEFAULT_ACCENT_HUE: Int = 96
    }
}
