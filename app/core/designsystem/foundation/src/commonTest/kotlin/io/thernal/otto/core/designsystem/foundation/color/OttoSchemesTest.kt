package io.thernal.otto.core.designsystem.foundation.color

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertTrue

class OttoSchemesTest {
    private val hues = (0 until 360 step 10).toList() + DsAccents.map { it.hue }

    private fun schemes(): List<Triple<String, ColorScheme, Int>> {
        return hues.flatMap { hue ->
            listOf(
                Triple("light $hue", ottoLightScheme(hue), hue),
                Triple("dark $hue", ottoDarkScheme(hue), hue),
            )
        }
    }

    private fun roles(scheme: ColorScheme): List<Color> {
        return with(scheme) {
            listOf(
                primary, onPrimary, primaryContainer, onPrimaryContainer, secondary, onSecondary, secondaryContainer,
                onSecondaryContainer, tertiary, onTertiary, tertiaryContainer, onTertiaryContainer, error, onError,
                errorContainer, onErrorContainer, background, onBackground, surface, onSurface, surfaceVariant,
                onSurfaceVariant, outline, outlineVariant, inverseSurface, inverseOnSurface, inversePrimary,
                surfaceDim, surfaceBright, surfaceContainerLowest, surfaceContainerLow, surfaceContainer,
                surfaceContainerHigh, surfaceContainerHighest,
            )
        }
    }

    @Test
    fun `every role is inside the sRGB gamut`() {
        schemes().forEach { (name, scheme, _) ->
            roles(scheme).forEach { color ->
                assertTrue(color.red in 0f..1f && color.green in 0f..1f && color.blue in 0f..1f, name)
            }
        }
    }

    private fun check(
        name: String,
        label: String,
        text: Color,
        on: Color,
        minimum: Double,
    ) {
        val ratio = contrastRatio(text, on)
        assertTrue(ratio >= minimum, "$name $label: $ratio < $minimum")
    }

    @Test
    fun `text roles keep 45 to 1 and icon roles 3 to 1 at every hue`() {
        schemes().forEach { (name, s, _) ->
            val text = 4.5
            check(name, "onPrimary", s.onPrimary, s.primary, text)
            check(name, "onPrimaryContainer", s.onPrimaryContainer, s.primaryContainer, text)
            check(name, "onSecondary", s.onSecondary, s.secondary, text)
            check(name, "onSecondaryContainer", s.onSecondaryContainer, s.secondaryContainer, text)
            check(name, "onTertiary", s.onTertiary, s.tertiary, text)
            check(name, "onTertiaryContainer", s.onTertiaryContainer, s.tertiaryContainer, text)
            check(name, "onError", s.onError, s.error, text)
            check(name, "onErrorContainer", s.onErrorContainer, s.errorContainer, text)
            check(name, "inverse", s.inverseOnSurface, s.inverseSurface, text)
            listOf(
                s.surface, s.surfaceDim, s.surfaceBright, s.surfaceContainerLowest, s.surfaceContainerLow,
                s.surfaceContainer, s.surfaceContainerHigh, s.surfaceContainerHighest, s.surfaceVariant,
            ).forEachIndexed { i, page ->
                check(name, "onSurface on #$i", s.onSurface, page, text)
                check(name, "onSurfaceVariant on #$i", s.onSurfaceVariant, page, text)
            }
            val icon = 3.0
            listOf(s.surface, s.surfaceContainer, s.surfaceContainerLowest).forEach { page ->
                check(name, "outline", s.outline, page, icon)
                check(name, "primary", s.primary, page, icon)
                check(name, "error", s.error, page, icon)
            }
            check(name, "inversePrimary", s.inversePrimary, s.inverseSurface, icon)
        }
    }
}
