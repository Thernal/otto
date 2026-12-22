package io.thernal.otto.core.designsystem.foundation.dimension

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Next to nothing in the app casts a shadow: a raised thing is a container of a deeper tone (Material 3's tonal
 * elevation). The steps stay for what lays itself out around an offset, and are all zero. The one exception is a
 * panel that rises from the input over the chat: its shadow falls upwards ([riseOffset] is negative).
 */
@Immutable
data class DsElevation(
    val elevation01: Dp = 0.dp,
    val elevation02: Dp = 0.dp,
    val elevation03: Dp = 0.dp,
    val riseRadius: Dp = 24.dp,
    val riseOffset: Dp = -RISE_HEIGHT.dp,
    val riseColor: Color = Color(color = RISE_SHADOW),
)

/** How far up the rising panel's shadow falls, in dp. */
private const val RISE_HEIGHT = 8

/** Black at 12 %. */
private const val RISE_SHADOW = 0x1F000000L
