package io.thernal.otto.core.designsystem.foundation.shape

import androidx.compose.runtime.Immutable

/**
 * Lucide's stroke, in its 24-unit viewport: [icon] at Lucide's own weight, as Material's outlined icons draw,
 * [iconHeavy] for a glyph that is the button itself, [iconLight] for a drawing behind live content.
 */
@Immutable
data class DsStroke(
    val icon: Float = 2f,
    val iconHeavy: Float = 2f,
    val iconLight: Float = 1.2f,
)
