package io.thernal.otto.core.designsystem.foundation.dimension

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * [modelMark] is the side of an agent's model letter. [targetMin] is Android's touch floor: a style shrinks the drawing, never the area. [sheetMax] is how tall a bottom
 * sheet grows before what it holds scrolls: the chat stays in sight above it on a phone.
 */
@Immutable
data class DsSize(
    val iconXs: Dp = 12.dp,
    val iconSign: Dp = 14.dp,
    val iconSm: Dp = 16.dp,
    val iconMd: Dp = 20.dp,
    val iconLg: Dp = 24.dp,
    val iconXl: Dp = 28.dp,
    val dot: Dp = 12.dp,
    val swatch: Dp = 8.dp,
    val badgeDot: Dp = 6.dp,
    val chip: Dp = 40.dp,
    val control: Dp = 56.dp,
    val key: Dp = 52.dp,
    val targetMin: Dp = 48.dp,
    val modelMark: Dp = 18.dp,
    val radioStroke: Dp = 2.dp,
    val sheetMax: Dp = 560.dp,
)
