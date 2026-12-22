package io.thernal.otto.core.designsystem.foundation.color

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * One colour of an ordered palette that tells things of a kind apart ([DsColors.hues]): [accent] for a mark — an
 * edge, a dot — at 3:1 or more on every page tone; [container] a pale fill, [onContainer] the ink on it.
 */
@Immutable
data class DsHue(
    val accent: Color,
    val container: Color,
    val onContainer: Color,
)

/** The hue at [place] (0-based); past the palette it wraps to the first. */
fun DsColors.hue(place: Int): DsHue {
    return hues[place.mod(hues.size)]
}
