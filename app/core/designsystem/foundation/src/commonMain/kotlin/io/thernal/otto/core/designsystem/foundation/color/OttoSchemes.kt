package io.thernal.otto.core.designsystem.foundation.color

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme

/*
 * Otto's Material 3 schemes, built in OkLCh from one accent hue (0..359). At the default hue every role is the
 * design's M3 token (`design/system/m3/tokens.css`, the tonal-spot scheme of Otto's yellow) that the manager
 * screens are drawn with: a cream page, warm ink, the olive action. Another hue keeps each role's lightness and
 * chroma, so every role keeps its contrast at every hue; chroma is lowered where the hue's gamut is narrower.
 * The neutrals carry the hue faintly, a little warmer, as Material's tonal spot does. Status hues (error) never follow the accent.
 */

/** The hue of the default accent: Otto's yellow. */
const val DEFAULT_ACCENT_HUE: Int = 96

private const val ERROR_HUE = 28
private const val TERTIARY_SHIFT = 60

/** The neutrals sit a little warmer than the accent, as the tonal spot of Otto's yellow puts them (hue 86). */
private const val NEUTRAL_SHIFT = -10

/** The light scheme of [accentHue]. */
fun ottoLightScheme(accentHue: Int = DEFAULT_ACCENT_HUE): ColorScheme {
    val h = accentHue.mod(FULL_TURN)
    val t = (h + TERTIARY_SHIFT).mod(FULL_TURN)
    val n = (h + NEUTRAL_SHIFT).mod(FULL_TURN)
    return lightColorScheme(
        primary = oklch(lightness = 0.482, chroma = 0.094, hue = h),
        onPrimary = oklch(lightness = 1.0, chroma = 0.0, hue = h),
        primaryContainer = oklch(lightness = 0.912, chroma = 0.114, hue = h),
        onPrimaryContainer = oklch(lightness = 0.23, chroma = 0.04, hue = h),
        secondary = oklch(lightness = 0.47, chroma = 0.045, hue = h),
        onSecondary = oklch(lightness = 1.0, chroma = 0.0, hue = h),
        secondaryContainer = oklch(lightness = 0.914, chroma = 0.052, hue = h),
        onSecondaryContainer = oklch(lightness = 0.395, chroma = 0.044, hue = h),
        tertiary = oklch(lightness = 0.45, chroma = 0.08, hue = t),
        onTertiary = oklch(lightness = 1.0, chroma = 0.0, hue = t),
        tertiaryContainer = oklch(lightness = 0.91, chroma = 0.06, hue = t),
        onTertiaryContainer = oklch(lightness = 0.35, chroma = 0.06, hue = t),
        error = oklch(lightness = 0.506, chroma = 0.193, hue = ERROR_HUE),
        onError = oklch(lightness = 1.0, chroma = 0.0, hue = ERROR_HUE),
        errorContainer = oklch(lightness = 0.918, chroma = 0.042, hue = ERROR_HUE),
        onErrorContainer = oklch(lightness = 0.417, chroma = 0.17, hue = ERROR_HUE),
        background = oklch(lightness = 0.982, chroma = 0.014, hue = n),
        onBackground = oklch(lightness = 0.223, chroma = 0.016, hue = n),
        surface = oklch(lightness = 0.982, chroma = 0.014, hue = n),
        onSurface = oklch(lightness = 0.223, chroma = 0.016, hue = n),
        surfaceVariant = oklch(lightness = 0.914, chroma = 0.02, hue = n),
        onSurfaceVariant = oklch(lightness = 0.395, chroma = 0.022, hue = n),
        outline = oklch(lightness = 0.57, chroma = 0.025, hue = n),
        outlineVariant = oklch(lightness = 0.828, chroma = 0.026, hue = n),
        scrim = oklch(lightness = 0.0, chroma = 0.0, hue = 0),
        inverseSurface = oklch(lightness = 0.3, chroma = 0.015, hue = n),
        inverseOnSurface = oklch(lightness = 0.95, chroma = 0.015, hue = n),
        inversePrimary = oklch(lightness = 0.826, chroma = 0.111, hue = h),
        surfaceDim = oklch(lightness = 0.89, chroma = 0.02, hue = n),
        surfaceBright = oklch(lightness = 0.982, chroma = 0.014, hue = n),
        surfaceContainerLowest = oklch(lightness = 1.0, chroma = 0.0, hue = n),
        surfaceContainerLow = oklch(lightness = 0.966, chroma = 0.02, hue = n),
        surfaceContainer = oklch(lightness = 0.948, chroma = 0.02, hue = n),
        surfaceContainerHigh = oklch(lightness = 0.931, chroma = 0.02, hue = n),
        surfaceContainerHighest = oklch(lightness = 0.914, chroma = 0.02, hue = n),
    )
}

/** The dark scheme of [accentHue]. */
fun ottoDarkScheme(accentHue: Int = DEFAULT_ACCENT_HUE): ColorScheme {
    val h = accentHue.mod(FULL_TURN)
    val t = (h + TERTIARY_SHIFT).mod(FULL_TURN)
    val n = (h + NEUTRAL_SHIFT).mod(FULL_TURN)
    return darkColorScheme(
        primary = oklch(lightness = 0.826, chroma = 0.111, hue = h),
        onPrimary = oklch(lightness = 0.31, chroma = 0.063, hue = h),
        primaryContainer = oklch(lightness = 0.398, chroma = 0.082, hue = h),
        onPrimaryContainer = oklch(lightness = 0.912, chroma = 0.114, hue = h),
        secondary = oklch(lightness = 0.82, chroma = 0.05, hue = h),
        onSecondary = oklch(lightness = 0.3, chroma = 0.04, hue = h),
        secondaryContainer = oklch(lightness = 0.395, chroma = 0.044, hue = h),
        onSecondaryContainer = oklch(lightness = 0.914, chroma = 0.052, hue = h),
        tertiary = oklch(lightness = 0.8, chroma = 0.08, hue = t),
        onTertiary = oklch(lightness = 0.3, chroma = 0.05, hue = t),
        tertiaryContainer = oklch(lightness = 0.4, chroma = 0.06, hue = t),
        onTertiaryContainer = oklch(lightness = 0.9, chroma = 0.05, hue = t),
        error = oklch(lightness = 0.838, chroma = 0.089, hue = ERROR_HUE),
        onError = oklch(lightness = 0.328, chroma = 0.134, hue = ERROR_HUE),
        errorContainer = oklch(lightness = 0.417, chroma = 0.17, hue = ERROR_HUE),
        onErrorContainer = oklch(lightness = 0.918, chroma = 0.042, hue = ERROR_HUE),
        background = oklch(lightness = 0.188, chroma = 0.016, hue = n),
        onBackground = oklch(lightness = 0.914, chroma = 0.02, hue = n),
        surface = oklch(lightness = 0.188, chroma = 0.016, hue = n),
        onSurface = oklch(lightness = 0.914, chroma = 0.02, hue = n),
        surfaceVariant = oklch(lightness = 0.329, chroma = 0.017, hue = n),
        onSurfaceVariant = oklch(lightness = 0.828, chroma = 0.026, hue = n),
        outline = oklch(lightness = 0.655, chroma = 0.025, hue = n),
        outlineVariant = oklch(lightness = 0.395, chroma = 0.022, hue = n),
        scrim = oklch(lightness = 0.0, chroma = 0.0, hue = 0),
        inverseSurface = oklch(lightness = 0.914, chroma = 0.02, hue = n),
        inverseOnSurface = oklch(lightness = 0.3, chroma = 0.015, hue = n),
        inversePrimary = oklch(lightness = 0.482, chroma = 0.094, hue = h),
        surfaceDim = oklch(lightness = 0.188, chroma = 0.016, hue = n),
        surfaceBright = oklch(lightness = 0.35, chroma = 0.017, hue = n),
        surfaceContainerLowest = oklch(lightness = 0.164, chroma = 0.015, hue = n),
        surfaceContainerLow = oklch(lightness = 0.223, chroma = 0.016, hue = n),
        surfaceContainer = oklch(lightness = 0.24, chroma = 0.015, hue = n),
        surfaceContainerHigh = oklch(lightness = 0.285, chroma = 0.016, hue = n),
        surfaceContainerHighest = oklch(lightness = 0.329, chroma = 0.017, hue = n),
    )
}

private const val FULL_TURN = 360
