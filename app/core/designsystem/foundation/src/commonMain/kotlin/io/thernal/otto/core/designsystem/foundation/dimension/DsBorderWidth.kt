package io.thernal.otto.core.designsystem.foundation.dimension

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Material's outlines are one hairline; [focus] is the focus ring; [edge], a coloured mark down a block's side. */
@Immutable
data class DsBorderWidth(
    val hairline: Dp = 1.dp,
    val strong: Dp = 1.dp,
    val outline: Dp = 1.dp,
    val focus: Dp = 2.dp,
    val edge: Dp = 3.dp,
)
