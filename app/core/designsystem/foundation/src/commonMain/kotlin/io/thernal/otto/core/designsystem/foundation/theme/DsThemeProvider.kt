package io.thernal.otto.core.designsystem.foundation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import io.thernal.otto.core.designsystem.foundation.color.LocalDsColors
import io.thernal.otto.core.designsystem.foundation.color.DEFAULT_ACCENT_HUE
import io.thernal.otto.core.designsystem.foundation.color.dsColors
import io.thernal.otto.core.designsystem.foundation.color.ottoDarkScheme
import io.thernal.otto.core.designsystem.foundation.color.ottoLightScheme
import io.thernal.otto.core.designsystem.foundation.typography.LocalDsTypography
import io.thernal.otto.core.designsystem.foundation.typography.materialTypography
import io.thernal.otto.core.designsystem.foundation.typography.rememberDsTypography

/**
 * Material 3 Expressive for everything under it: Otto's scheme built from [accentHue] (OkLCh, 0..359), or — only
 * when [useWallpaper] is set, on Android 12 and later — the wallpaper's; and the app's own
 * names for the same colours and type ([DsTheme]). The type is the system's font with no letter spacing, as the
 * design draws it, unless the caller brings its own: [textFont] sets the text, key and poster family, and [isFlat]
 * sets inline code at 13 sp, as a desktop window does.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DsThemeProvider(
    isDark: Boolean = isSystemInDarkTheme(),
    accentHue: Int = DEFAULT_ACCENT_HUE,
    useWallpaper: Boolean = false,
    textFont: FontFamily? = null,
    isFlat: Boolean = false,
    content: @Composable () -> Unit,
) {
    val wallpaper = if (useWallpaper) {
        systemScheme(isDark)
    } else {
        null
    }
    val scheme = wallpaper ?: remember(accentHue, isDark) {
        if (isDark) {
            ottoDarkScheme(accentHue)
        } else {
            ottoLightScheme(accentHue)
        }
    }
    val colors = remember(scheme, isDark) { dsColors(scheme = scheme, isDark = isDark) }
    val typography = rememberDsTypography(textFont = textFont, isFlat = isFlat)
    val rounding = DsTheme.rounding
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        typography = remember(typography) { materialTypography(typography) },
        shapes = Shapes(
            extraSmall = rounding.radiusXs,
            small = rounding.radiusSm,
            medium = rounding.radiusMd,
            large = rounding.radiusLg,
        ),
    ) {
        CompositionLocalProvider(
            LocalDsColors provides colors,
            LocalDsTypography provides typography,
            content = content,
        )
    }
}
