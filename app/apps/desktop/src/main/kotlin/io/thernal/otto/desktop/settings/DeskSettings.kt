package io.thernal.otto.desktop.settings

/** What the owner chose, kept on this computer: the theme, and whether the first open ([isWelcomed]) is over. */
data class DeskSettings(
    val theme: ThemeChoice = ThemeChoice.System,
    val isWelcomed: Boolean = false,
)
