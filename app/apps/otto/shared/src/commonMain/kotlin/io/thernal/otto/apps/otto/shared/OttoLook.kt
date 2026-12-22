package io.thernal.otto.apps.otto.shared

import androidx.compose.ui.graphics.Color
import io.thernal.otto.core.storage.api.data.ThemeMode

/**
 * What the platform's own window goes by: the theme the owner chose and whether it is dark now, whether the splash is
 * over it, and the ground the app lies on.
 */
data class OttoLook(
    val mode: ThemeMode,
    val isDark: Boolean,
    val isSplashShown: Boolean,
    val ground: Color,
)
