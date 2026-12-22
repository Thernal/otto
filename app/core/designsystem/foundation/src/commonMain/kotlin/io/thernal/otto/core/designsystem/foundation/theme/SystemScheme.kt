package io.thernal.otto.core.designsystem.foundation.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

/** The system's own scheme (Android 12 and later: from the wallpaper), `null` where there is none. */
@Composable
internal expect fun systemScheme(isDark: Boolean): ColorScheme?
