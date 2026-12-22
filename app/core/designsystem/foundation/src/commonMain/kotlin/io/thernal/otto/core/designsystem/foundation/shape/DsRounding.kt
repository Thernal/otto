package io.thernal.otto.core.designsystem.foundation.shape

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.dp

/** The phone's corners of `tokens.css`, for the components drawn before it; and the full pill. */
@Immutable
data class DsRounding(
    val radiusXs: RoundedCornerShape = RoundedCornerShape(6.dp),
    val radiusSm: RoundedCornerShape = RoundedCornerShape(10.dp),
    val radiusMd: RoundedCornerShape = RoundedCornerShape(12.dp),
    val radiusLg: RoundedCornerShape = RoundedCornerShape(14.dp),
    val radiusSheet: RoundedCornerShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
    val radiusPill: RoundedCornerShape = RoundedCornerShape(percent = 50),
)
