package io.thernal.otto.core.designsystem.components.swatch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.thernal.otto.core.designsystem.foundation.color.hue
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** A small round of [color] beside a name it marks — decorative: the name beside it says what it is. */
@Composable
fun DsSwatch(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(DsTheme.size.swatch)
            .background(color = color, shape = DsTheme.rounding.radiusPill),
    )
}

@DsPreview
@Composable
private fun Preview() {
    Row(horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8)) {
        DsTheme.colors.hues.indices.forEach { place -> DsSwatch(color = DsTheme.colors.hue(place).accent) }
    }
}
