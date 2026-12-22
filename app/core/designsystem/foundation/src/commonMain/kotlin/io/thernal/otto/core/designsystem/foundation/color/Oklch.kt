package io.thernal.otto.core.designsystem.foundation.color

import androidx.compose.ui.graphics.Color
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * A colour as OkLCh: [lightness] 0..1, [chroma] 0..~0.4, [hue] in degrees. The result is in the sRGB gamut: a
 * colour outside it is brought in by lowering the chroma, never by clipping, so its lightness and hue hold.
 */
fun oklch(
    lightness: Double,
    chroma: Double,
    hue: Double,
): Color {
    val rgb = oklchToSrgb(lightness = lightness, chroma = chroma, hue = hue)
    return Color(red = rgb[0].toFloat(), green = rgb[1].toFloat(), blue = rgb[2].toFloat())
}

/** [oklch] with whole-number hue and lightness and chroma as given by the design's tokens (`oklch(89% 0.18 96)`). */
fun oklch(
    lightness: Double,
    chroma: Double,
    hue: Int,
): Color {
    return oklch(lightness = lightness, chroma = chroma, hue = hue.toDouble())
}

/** The gamma-encoded sRGB components (0..1) of an OkLCh colour, chroma lowered until it is in gamut. */
internal fun oklchToSrgb(
    lightness: Double,
    chroma: Double,
    hue: Double,
): DoubleArray {
    val l = lightness.coerceIn(0.0, 1.0)
    val full = linearRgb(lightness = l, chroma = chroma, hue = hue)
    val linear = if (isInGamut(full)) {
        full
    } else {
        var low = 0.0
        var high = chroma
        repeat(GAMUT_STEPS) {
            val mid = (low + high) / 2
            if (isInGamut(linearRgb(lightness = l, chroma = mid, hue = hue))) {
                low = mid
            } else {
                high = mid
            }
        }
        linearRgb(lightness = l, chroma = low, hue = hue)
    }
    return DoubleArray(3) { encode(linear[it].coerceIn(0.0, 1.0)) } // TODO: Detekt [MagicNumber: This expression contains a magic number. Consider defining it to a well named constant.]
}

/** Whether the colour is inside the sRGB gamut without lowering its chroma. */
internal fun isOklchInGamut(
    lightness: Double,
    chroma: Double,
    hue: Double,
): Boolean {
    return isInGamut(linearRgb(lightness = lightness, chroma = chroma, hue = hue))
}

private fun isInGamut(linear: DoubleArray): Boolean {
    return linear.all { it >= -GAMUT_EPSILON && it <= 1 + GAMUT_EPSILON }
}

private fun linearRgb(
    lightness: Double,
    chroma: Double,
    hue: Double,
): DoubleArray {
    val radians = hue * kotlin.math.PI / HALF_TURN
    val a = chroma * cos(radians)
    val b = chroma * sin(radians)
    val l = (lightness + 0.3963377774 * a + 0.2158037573 * b).let { it * it * it } // TODO: Detekt [MagicNumber: This expression contains a magic number. Consider defining it to a well named constant.]
    val m = (lightness - 0.1055613458 * a - 0.0638541728 * b).let { it * it * it } // TODO: Detekt [MagicNumber: This expression contains a magic number. Consider defining it to a well named constant.]
    val s = (lightness - 0.0894841775 * a - 1.2914855480 * b).let { it * it * it } // TODO: Detekt [MagicNumber: This expression contains a magic number. Consider defining it to a well named constant.]
    return doubleArrayOf(
        4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s, // TODO: Detekt [MagicNumber: This expression contains a magic number. Consider defining it to a well named constant.]
        -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s, // TODO: Detekt [MagicNumber: This expression contains a magic number. Consider defining it to a well named constant.]
        -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s, // TODO: Detekt [MagicNumber: This expression contains a magic number. Consider defining it to a well named constant.]
    )
}

private fun encode(linear: Double): Double {
    return if (linear <= 0.0031308) { // TODO: Detekt [MagicNumber: This expression contains a magic number. Consider defining it to a well named constant.]
        12.92 * linear // TODO: Detekt [MagicNumber: This expression contains a magic number. Consider defining it to a well named constant.]
    } else {
        1.055 * linear.pow(1 / 2.4) - 0.055 // TODO: Detekt [MagicNumber: This expression contains a magic number. Consider defining it to a well named constant.]
    }
}

/** The relative luminance (WCAG) of a colour. */
internal fun relativeLuminance(color: Color): Double {
    fun channel(value: Float): Double {
        val v = value.toDouble()
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4) // TODO: Detekt [BracesOnIfStatements: Missing braces on this branch, add them., MagicNumber: This expression contains a magic number. Consider defining it to a well named constant.]
    }
    return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue) // TODO: Detekt [MagicNumber: This expression contains a magic number. Consider defining it to a well named constant.]
}

/** The WCAG contrast ratio of two colours, 1..21. */
internal fun contrastRatio(
    first: Color,
    second: Color,
): Double {
    val a = relativeLuminance(first)
    val b = relativeLuminance(second)
    return (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05) // TODO: Detekt [MagicNumber: This expression contains a magic number. Consider defining it to a well named constant.]
}

private const val GAMUT_STEPS = 24
private const val GAMUT_EPSILON = 1e-6
private const val HALF_TURN = 180.0
