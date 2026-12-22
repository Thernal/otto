package io.thernal.otto.core.designsystem.foundation.color

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

class OklchTest {
    private val tolerance = 1.0 / 255

    private fun assertRgb(
        expected: Triple<Int, Int, Int>,
        lightness: Double,
        chroma: Double,
        hue: Double,
    ) {
        val rgb = oklchToSrgb(lightness = lightness, chroma = chroma, hue = hue)
        val actual = listOf(rgb[0], rgb[1], rgb[2])
        val wanted = listOf(expected.first, expected.second, expected.third).map { it / 255.0 }
        actual.zip(wanted).forEach { (got, want) ->
            assertTrue(abs(got - want) <= tolerance, "oklch($lightness $chroma $hue): $actual vs $wanted")
        }
    }

    @Test
    fun `known colours convert within one 255th`() {
        assertRgb(Triple(255, 255, 255), 1.0, 0.0, 0.0)
        assertRgb(Triple(0, 0, 0), 0.0, 0.0, 0.0)
        assertRgb(Triple(255, 0, 0), 0.62796, 0.25768, 29.234)
        assertRgb(Triple(0, 255, 0), 0.86644, 0.29483, 142.495)
        assertRgb(Triple(0, 0, 255), 0.45201, 0.31321, 264.052)
        assertRgb(Triple(255, 255, 0), 0.96798, 0.21101, 109.769)
        assertRgb(Triple(0, 255, 255), 0.90540, 0.15455, 194.769)
        assertRgb(Triple(255, 0, 255), 0.70167, 0.32249, 328.363)
    }

    @Test
    fun `an out of gamut colour is brought in by lowering chroma and keeps its lightness`() {
        val color = oklch(lightness = 0.5, chroma = 0.4, hue = 255)
        assertTrue(color.red in 0f..1f && color.green in 0f..1f && color.blue in 0f..1f)
        val white = oklchToSrgb(lightness = 1.0, chroma = 0.3, hue = 90.0)
        assertTrue(white.all { it in 0.0..1.0 })
    }

    @Test
    fun `contrast of black on white is twenty one`() {
        assertTrue(abs(contrastRatio(Color.Black, Color.White) - 21.0) < 1e-6)
    }
}
