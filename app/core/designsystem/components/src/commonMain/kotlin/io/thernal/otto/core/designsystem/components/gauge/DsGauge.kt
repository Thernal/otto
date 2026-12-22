package io.thernal.otto.core.designsystem.components.gauge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.gauge.preview.DsGaugePreview
import io.thernal.otto.core.designsystem.components.gauge.preview.DsGaugePreviewProvider
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.text.rememberChWidth
import io.thernal.otto.core.designsystem.foundation.dimension.withFontScale
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * An account's remaining budget, in ink only. As a tile ([DsDensity.Touch], 120 dp wide): the [name] and the
 * [number] (the 5-hour window's share left, in a 3 ch slot), the thick 5-hour bar ([fiveLeft], 0 to 1) and the thin
 * weekly bar ([weekLeft]) each after its unit, and the [refillIcon] with the [reset] time, which turns ink when the
 * account is [isOut]. As a row ([DsDensity.Desk], 30 dp): the name, both bars stacked, the number, the reset; the
 * units are left to [description], which a screen reader says for either.
 */
@Composable
fun DsGauge(
    name: String,
    number: String,
    fiveLeft: Float,
    weekLeft: Float,
    reset: String,
    refillIcon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    isOut: Boolean = false,
    density: DsDensity = DsDensity.Touch,
    fiveUnit: String = "5h",
    weekUnit: String = "7d",
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val frame = DsTheme.frame
    val nameStyle = typography.label.copy(fontWeight = typography.weights.medium)
    val numberStyle = typography.captionNum.copy(fontWeight = typography.weights.medium)
    val mono = typography.caption.copy(fontFamily = typography.fonts.mono)
    val resetColor = if (isOut) {
        colors.content01
    } else {
        colors.content02
    }
    val countWidth = rememberChWidth(style = numberStyle, count = frame.countChars)
    val ageWidth = rememberChWidth(style = typography.captionNum, count = frame.ageChars)
    val semantics = Modifier.clearAndSetSemantics { contentDescription = description }
    val resetInfo = @Composable { info: Modifier ->
        Row(
            modifier = info,
            horizontalArrangement = Arrangement.spacedBy(space = space.space4, alignment = Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DsIcon(icon = refillIcon, contentDescription = null, size = DsTheme.size.iconSm, tint = resetColor)
            DsText(text = reset, style = typography.captionNum, color = resetColor, maxLines = 1)
        }
    }

    if (density == DsDensity.Desk) {
        Row(
            modifier = modifier
                .then(semantics)
                .fillMaxWidth()
                .height(GAUGE_ROW.withFontScale())
                .padding(horizontal = space.space8),
            horizontalArrangement = Arrangement.spacedBy(space.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DsText(
                text = name,
                modifier = Modifier.weight(1f),
                style = nameStyle,
                color = colors.content01,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Column(modifier = Modifier.weight(ROW_BARS), verticalArrangement = Arrangement.spacedBy(space.space4)) {
                DsGaugeBar(left = fiveLeft, thickness = THICK, color = colors.content02)
                DsGaugeBar(left = weekLeft, thickness = THIN, color = colors.content03)
            }
            DsText(
                text = number,
                modifier = Modifier.width(countWidth),
                style = numberStyle,
                color = colors.content01,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
            resetInfo(Modifier.width(ageWidth + DsTheme.size.iconSm))
        }
        return
    }
    Column(
        modifier = modifier
            .then(semantics)
            .width(frame.tileGauge)
            .background(color = colors.background04, shape = DsTheme.rounding.radiusMd)
            .padding(horizontal = space.space12, vertical = space.space10),
        verticalArrangement = Arrangement.spacedBy(space.space4),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(space.space6),
            verticalAlignment = Alignment.Bottom,
        ) {
            DsText(
                text = name,
                modifier = Modifier.weight(1f),
                style = nameStyle,
                color = colors.content01,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            DsText(
                text = number,
                modifier = Modifier.widthIn(min = countWidth),
                style = numberStyle.copy(fontWeight = typography.weights.bold),
                color = colors.content01,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(space.space6),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DsText(text = fiveUnit, style = mono, color = colors.content02, maxLines = 1)
            DsGaugeBar(left = fiveLeft, thickness = THICK, color = colors.content02)
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(space.space6),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DsText(text = weekUnit, style = mono, color = colors.content02, maxLines = 1)
            DsGaugeBar(left = weekLeft, thickness = THIN, color = colors.content03)
        }
        resetInfo(Modifier)
    }
}

private val GAUGE_ROW = 30.dp
private val THICK = 6.dp
private val THIN = 2.dp
private const val ROW_BARS = 1.4f

@DsPreview
@Composable
private fun Preview(@PreviewParameter(DsGaugePreviewProvider::class) sample: DsGaugePreview) {
    DsGauge(
        name = sample.name,
        number = sample.number,
        fiveLeft = sample.fiveLeft,
        weekLeft = sample.weekLeft,
        reset = sample.reset,
        refillIcon = Lucide.RefreshCw,
        description = sample.name,
        isOut = sample.isOut,
        density = sample.density,
    )
}
