package io.thernal.otto.core.designsystem.foundation.ot

import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import io.thernal.otto.core.designsystem.foundation.color.LocalDsColors
import io.thernal.otto.core.designsystem.foundation.color.dsColors
import io.thernal.otto.core.designsystem.foundation.typography.LocalDsTypography
import io.thernal.otto.core.designsystem.foundation.typography.materialTypography
import io.thernal.otto.core.designsystem.foundation.typography.rememberDsTypography

val LocalOtColors = staticCompositionLocalOf { OtDark }
val LocalOtType = staticCompositionLocalOf<OtType> { error("No OtTheme above") }
val LocalOtMetrics = staticCompositionLocalOf { OtMetrics.Desk }
val LocalOtDevice = staticCompositionLocalOf { OtDevice.Desk }

/** Otto's design system: Linear's look, the window's and the phone's measures. */
object OtTheme {
    val colors: OtColors
        @Composable @ReadOnlyComposable
        get() = LocalOtColors.current

    val type: OtType
        @Composable @ReadOnlyComposable
        get() = LocalOtType.current

    val metrics: OtMetrics
        @Composable @ReadOnlyComposable
        get() = LocalOtMetrics.current

    val device: OtDevice
        @Composable @ReadOnlyComposable
        get() = LocalOtDevice.current

    val isPhone: Boolean
        @Composable @ReadOnlyComposable
        get() = LocalOtDevice.current == OtDevice.Phone
}

/**
 * Everything under it in Otto's design: [OtTheme]'s colours, type and measures for [device], dark or light. Material's
 * own components and the screens not yet drawn again read the same values: Material's scheme and the older `DsTheme`
 * names are made from Linear's, so nothing under it keeps the earlier look.
 */
@Composable
fun OtThemeProvider(
    isDark: Boolean,
    device: OtDevice,
    content: @Composable () -> Unit,
) {
    val colors = if (isDark) {
        OtDark
    } else {
        OtLight
    }
    val type = rememberOtType(device)
    val metrics = OtMetrics.of(device)
    val scheme = remember(colors) { colors.toMaterial() }
    // Material's outline is a hairline here: the older screens' quiet words take their own ink.
    val legacyColors = remember(scheme, isDark) {
        dsColors(scheme = scheme, isDark = isDark).copy(content03 = colors.content05)
    }
    val legacyType = rememberDsTypography(textFont = type.text, isFlat = device == OtDevice.Desk)
    val selection = remember(
        colors,
    ) {
        TextSelectionColors(
            handleColor = colors.interactive01,
            backgroundColor = colors.tint(color = colors.interactive01, percent = 45),
        )
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = remember(legacyType) { materialTypography(legacyType) },
        shapes = Shapes(
            extraSmall = RoundedCornerShape(metrics.radiusXs),
            small = RoundedCornerShape(metrics.radiusSm),
            medium = RoundedCornerShape(metrics.radiusMd),
            large = RoundedCornerShape(metrics.radiusLg),
            extraLarge = RoundedCornerShape(metrics.radiusXl),
        ),
    ) {
        CompositionLocalProvider(
            LocalOtColors provides colors,
            LocalOtType provides type,
            LocalOtMetrics provides metrics,
            LocalOtDevice provides device,
            LocalDsColors provides legacyColors,
            LocalDsTypography provides legacyType,
            LocalTextSelectionColors provides selection,
            content = content,
        )
    }
}

/** Material's roles over Linear's values: the page is the surface, what floats its containers, the accent primary. */
fun OtColors.toMaterial(): ColorScheme {
    val accentTint = tint(color = interactive01, percent = 16).compositeOver(background02)
    val dangerTint = tint(color = danger, percent = 18).compositeOver(background02)
    val outline = border02.compositeOver(background02)
    val outlineVariant = border01.compositeOver(background02)
    return if (isDark) {
        darkColorScheme(
            primary = interactive01,
            onPrimary = contentOnAccent,
            primaryContainer = accentTint,
            onPrimaryContainer = content01,
            secondary = content05,
            onSecondary = background01,
            secondaryContainer = background07,
            onSecondaryContainer = content01,
            tertiary = interactive03,
            onTertiary = contentOnAccent,
            tertiaryContainer = accentTint,
            onTertiaryContainer = content01,
            background = background01, onBackground = content01, surface = background02, onSurface = content01,
            surfaceVariant = background03, onSurfaceVariant = content05, surfaceTint = Color.Transparent,
            inverseSurface = content01, inverseOnSurface = background02, inversePrimary = interactive05,
            error = danger, onError = contentOnAccent, errorContainer = dangerTint, onErrorContainer = dangerText,
            outline = outline, outlineVariant = outlineVariant, scrim = Color.Black,
            surfaceBright = background05, surfaceDim = background01, surfaceContainerLowest = background01,
            surfaceContainerLow = background02, surfaceContainer = background03, surfaceContainerHigh = background04,
            surfaceContainerHighest = background07,
        )
    } else {
        lightColorScheme(
            primary = interactive01,
            onPrimary = contentOnAccent,
            primaryContainer = accentTint,
            onPrimaryContainer = content01,
            secondary = content05,
            onSecondary = background03,
            secondaryContainer = background07,
            onSecondaryContainer = content01,
            tertiary = interactive03,
            onTertiary = contentOnAccent,
            tertiaryContainer = accentTint,
            onTertiaryContainer = content01,
            background = background01, onBackground = content01, surface = background02, onSurface = content01,
            surfaceVariant = background06, onSurfaceVariant = content05, surfaceTint = Color.Transparent,
            inverseSurface = content01, inverseOnSurface = background02, inversePrimary = interactive05,
            error = danger, onError = contentOnAccent, errorContainer = dangerTint, onErrorContainer = dangerText,
            outline = outline, outlineVariant = outlineVariant, scrim = Color.Black,
            surfaceBright = background03, surfaceDim = background01, surfaceContainerLowest = background03,
            surfaceContainerLow = background02, surfaceContainer = background06, surfaceContainerHigh = background07,
            surfaceContainerHighest = background07,
        )
    }
}
