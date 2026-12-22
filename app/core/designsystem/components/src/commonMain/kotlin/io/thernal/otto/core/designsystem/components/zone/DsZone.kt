package io.thernal.otto.core.designsystem.components.zone

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.Dp
import com.composables.icons.lucide.Hand
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.text.rememberChWidth
import io.thernal.otto.core.designsystem.components.tooltip.DsTooltip
import io.thernal.otto.core.designsystem.components.zone.preview.DsZonePreview
import io.thernal.otto.core.designsystem.components.zone.preview.DsZonePreviewProvider
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.dimension.withFontScale
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * A fixed-size card of the dashboard: a head (an [icon], the [title], a [count] that reads "99+" past 99 or `null`
 * for none, and an [end] slot for its keys) over a body that is always [bodyHeight] high, whatever it holds: what
 * is too much is clipped, what is little leaves space. The count has a slot of three characters, so a number
 * changing in it moves nothing. [isLit] turns the icon and the count to the attention colour and nothing else;
 * [isStale] draws the body quiet — what it shows is from an earlier time — and leaves the head. With [onHeadPress],
 * the icon, the title and the count are one key ([headPressLabel] says what it does), the end slot's keys apart.
 * [isCollapsed] draws the head alone: the body is not composed and the zone is its head high. [headTooltip] is what hovering the icon, the title and the count says: what the count counts.
 */
@Composable
fun DsZone(
    icon: ImageVector,
    title: String,
    count: Int?,
    bodyHeight: Dp,
    modifier: Modifier = Modifier,
    isLit: Boolean = false,
    density: DsDensity = DsDensity.Touch,
    isStale: Boolean = false,
    isCollapsed: Boolean = false,
    onHeadPress: (() -> Unit)? = null,
    headPressLabel: String? = null,
    headTooltip: String? = null,
    end: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val frame = DsTheme.frame
    val accent = if (isLit) {
        colors.attention
    } else {
        colors.content02
    }
    val headHeight = when (density) {
        DsDensity.Touch -> frame.zoneHead
        DsDensity.Desk -> frame.zoneHeadDesk
    }
    val bodyAlpha = if (isStale) {
        DsTheme.metrics.opacityQuiet
    } else {
        1f
    }
    val countStyle = typography.labelNum.copy(fontWeight = typography.weights.medium)
    val countWidth = rememberChWidth(style = countStyle, count = frame.countChars)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(DsTheme.rounding.radiusLg)
            .background(color = colors.background02),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(headHeight.withFontScale())
                .padding(start = DsTheme.space.space16, end = DsTheme.space.space8),
            horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val interactionSource = remember { MutableInteractionSource() }
            val headKey = @Composable {
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clip(DsTheme.rounding.radiusSm)
                        .then(
                            if (onHeadPress != null) {
                                Modifier.pressable(
                                    onPress = onHeadPress,
                                    interactionSource = interactionSource,
                                    label = headPressLabel,
                                )
                            } else {
                                Modifier
                            },
                        ),
                    horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DsIcon(icon = icon, contentDescription = null, tint = accent)
                    DsText(
                        text = title,
                        style = typography.label.copy(fontWeight = typography.weights.medium),
                        color = colors.content01,
                        maxLines = 1,
                    )
                    if (count != null) {
                        DsText(
                            text = countLabel(count),
                            modifier = Modifier.widthIn(min = countWidth),
                            style = countStyle,
                            color = accent,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (headTooltip != null) {
                DsTooltip(text = headTooltip, modifier = Modifier.fillMaxHeight()) { headKey() }
            } else {
                headKey()
            }
            Spacer(modifier = Modifier.weight(1f))
            if (end != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space4),
                    verticalAlignment = Alignment.CenterVertically,
                    content = end,
                )
            }
        }
        if (!isCollapsed) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(bodyHeight.withFontScale())
                    .clipToBounds()
                    .alpha(bodyAlpha)
                    .padding(BodyPadding),
                content = content,
            )
        }
    }
}

private fun countLabel(count: Int): String {
    return if (count > MAX_COUNT) {
        "$MAX_COUNT+"
    } else {
        count.toString()
    }
}

private val BodyPadding = PaddingValues(
    start = DsTheme.space.space8,
    end = DsTheme.space.space8,
    bottom = DsTheme.space.space8,
)
private const val MAX_COUNT = 99

@DsPreview
@Composable
private fun Preview(@PreviewParameter(DsZonePreviewProvider::class) sample: DsZonePreview) {
    DsZone(
        icon = Lucide.Hand,
        title = "Needs you",
        count = sample.count,
        bodyHeight = DsTheme.frame.zoneNeeds,
        isLit = sample.isLit,
        density = sample.density,
        isStale = sample.isStale,
    ) {
        DsText(text = "Body")
    }
}
