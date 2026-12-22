package io.thernal.otto.core.designsystem.foundation.typography

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontWeight

/** Material's weights: text regular, labels and titles medium; nothing heavier than semibold. */
@Immutable
data class DsFontWeights(
    val regular: FontWeight = FontWeight.Normal,
    val medium: FontWeight = FontWeight.Medium,
    val bold: FontWeight = FontWeight.SemiBold,
    val heavy: FontWeight = FontWeight.SemiBold,
    val black: FontWeight = FontWeight.SemiBold,
)
