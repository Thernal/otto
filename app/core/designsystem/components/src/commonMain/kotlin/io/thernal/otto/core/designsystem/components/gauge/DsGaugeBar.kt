package io.thernal.otto.core.designsystem.components.gauge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** A bar of ink only: [left] (0 to 1) of it in [color], the rest on the track; a short bar reads by its length. */
@Composable
internal fun DsGaugeBar(
    left: Float,
    thickness: Dp,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(thickness)
            .clip(DsTheme.rounding.radiusPill)
            .background(DsTheme.colors.background03),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(left.coerceIn(minimumValue = 0f, maximumValue = 1f))
                .background(color),
        )
    }
}
