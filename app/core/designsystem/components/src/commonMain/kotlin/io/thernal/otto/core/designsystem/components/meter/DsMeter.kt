package io.thernal.otto.core.designsystem.components.meter

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.clip
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import io.thernal.otto.core.designsystem.components.tone.DsTone
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * How much is left, as Material's linear progress: a rounded track filled to [left] (0 to 1). [DsTone.Warn] fills
 * it in the attention colour, [DsTone.Bad] in the error colour, else in the primary.
 */
@Composable
fun DsMeter(
    left: Float,
    modifier: Modifier = Modifier,
    tone: DsTone = DsTone.Neutral,
) {
    val colors = DsTheme.colors
    val scheme = MaterialTheme.colorScheme
    val fill = when (tone) {
        DsTone.Neutral -> scheme.primary
        DsTone.Warn -> colors.attention
        DsTone.Bad -> scheme.error
    }
    val share = left.coerceIn(minimumValue = 0f, maximumValue = 1f)
    Box(
        modifier = modifier
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(current = share, range = 0f..1f) }
            .fillMaxWidth()
            .height(TrackHeight)
            .clip(DsTheme.rounding.radiusPill)
            .background(scheme.surfaceContainerHighest),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(share)
                .fillMaxHeight()
                .clip(DsTheme.rounding.radiusPill)
                .background(fill),
        )
    }
}

private val TrackHeight = 8.dp

@DsPreview
@Composable
private fun Preview() {
    Column(
        modifier = Modifier.width(DsTheme.space.space32 * 5),
        verticalArrangement = Arrangement.spacedBy(DsTheme.space.space12),
    ) {
        DsMeter(left = 0.82f, modifier = Modifier.fillMaxWidth())
        DsMeter(left = 0.64f, modifier = Modifier.fillMaxWidth())
        DsMeter(left = 0.28f, modifier = Modifier.fillMaxWidth(), tone = DsTone.Warn)
        DsMeter(left = 0f, modifier = Modifier.fillMaxWidth(), tone = DsTone.Bad)
    }
}
