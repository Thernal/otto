package io.thernal.otto.core.designsystem.foundation.color

import androidx.compose.ui.graphics.Color

/*
 * The load budget's weights, from the fixed palette: they never follow the chosen accent, and are never the attention
 * amber or the error red, which stay for what needs you and what failed.
 */

/** A light agent's share of the budget: the palette's teal. */
val DsColors.loadLight: Color
    get() = hue(LOAD_LIGHT_PLACE).accent

/** A normal agent's share of the budget: the palette's blue. */
val DsColors.loadNormal: Color
    get() = hue(LOAD_NORMAL_PLACE).accent

/** A heavy agent's share of the budget: the palette's violet. */
val DsColors.loadHeavy: Color
    get() = hue(LOAD_HEAVY_PLACE).accent

private const val LOAD_LIGHT_PLACE = 5
private const val LOAD_NORMAL_PLACE = 0
private const val LOAD_HEAVY_PLACE = 3
