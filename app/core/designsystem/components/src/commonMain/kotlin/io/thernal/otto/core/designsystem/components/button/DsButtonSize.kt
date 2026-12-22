package io.thernal.otto.core.designsystem.components.button

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp

/** [side] is the square of an icon-only key, [icon] its glyph and [iconStroke] the glyph's weight. */
@Immutable
data class DsButtonSize(
    val minHeight: Dp,
    val padding: PaddingValues,
    val textStyle: TextStyle,
    val side: Dp,
    val icon: Dp,
    val iconStroke: Float,
) {
    companion object
}
