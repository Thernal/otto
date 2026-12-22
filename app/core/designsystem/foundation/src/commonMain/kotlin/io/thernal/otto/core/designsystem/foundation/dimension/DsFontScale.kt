package io.thernal.otto.core.designsystem.foundation.dimension

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

/** A fixed frame that holds text, grown with the user's font size (up to twice): zones are fixed against content, not against the font. */
@Composable
fun Dp.withFontScale(): Dp {
    val scale = LocalDensity.current.fontScale.coerceIn(minimumValue = 1f, maximumValue = MAX_FONT_SCALE)

    return this * scale
}

private const val MAX_FONT_SCALE = 2f
