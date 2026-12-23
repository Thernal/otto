package io.thernal.otto.core.storage.api.data

/** Light or dark: [System] follows the device. */
enum class ThemeMode { System, Light, Dark }

/** The theme the owner chose. */
data class ThemeSettings(
    val mode: ThemeMode = ThemeMode.System,
)
