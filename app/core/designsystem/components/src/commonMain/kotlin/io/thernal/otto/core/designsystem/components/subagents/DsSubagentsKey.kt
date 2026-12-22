package io.thernal.otto.core.designsystem.components.subagents

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Users
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.subagents.preview.DsSubagentsKeyPreview
import io.thernal.otto.core.designsystem.components.subagents.preview.DsSubagentsKeyPreviewProvider
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The key in an agent's head that opens its subagents: the people mark and how many ([count]), a pill like the head's
 * other keys. [DsSubagentsStatus.Running] fills it tonal; [DsSubagentsStatus.Waiting] fills it amber and adds a badge
 * with how many [waiting] ask; [DsSubagentsStatus.Done] leaves an outline. [contentDescription] says it all aloud.
 */
@Composable
fun DsSubagentsKey(
    count: Int,
    waiting: Int,
    status: DsSubagentsStatus,
    contentDescription: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    density: DsDensity = DsDensity.Touch,
) {
    val colors = DsTheme.colors
    val space = DsTheme.space
    val scheme = MaterialTheme.colorScheme
    val fill = when (status) {
        DsSubagentsStatus.Running -> scheme.secondaryContainer
        DsSubagentsStatus.Waiting -> colors.attentionBg
        DsSubagentsStatus.Done -> Color.Transparent
    }
    val ink = when (status) {
        DsSubagentsStatus.Running -> scheme.onSecondaryContainer
        DsSubagentsStatus.Waiting -> colors.attention
        DsSubagentsStatus.Done -> colors.content02
    }
    val isDesk = density == DsDensity.Desk
    val shape = DsTheme.rounding.radiusPill
    val minHeight = if (isDesk) {
        DsTheme.frame.keyDesk
    } else {
        DsTheme.size.targetMin
    }
    val height = if (isDesk) {
        DsTheme.frame.keyDesk
    } else {
        DsTheme.size.chip - space.space4
    }

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = minHeight)
            .pressable(
                onPress = onOpen,
                interactionSource = remember { MutableInteractionSource() },
                label = contentDescription,
            )
            .clearAndSetSemantics { this.contentDescription = contentDescription }
            .padding(horizontal = space.space4),
        contentAlignment = Alignment.Center,
    ) {
        Box {
            Row(
                modifier = Modifier
                    .height(height)
                    .clip(shape)
                    .background(fill)
                    .then(
                        if (status == DsSubagentsStatus.Done) {
                            Modifier.border(
                                width = DsTheme.borderWidth.hairline,
                                color = colors.border01,
                                shape = shape,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .padding(start = space.space10, end = space.space12),
                horizontalArrangement = Arrangement.spacedBy(space.space4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DsIcon(icon = Lucide.Users, contentDescription = null, size = DsTheme.size.iconSm, tint = ink)
                DsText(
                    text = count.toString(),
                    style = DsTheme.typography.labelNum.copy(fontWeight = DsTheme.typography.weights.medium),
                    color = ink,
                    maxLines = 1,
                )
            }
            if (status == DsSubagentsStatus.Waiting && waiting > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = BadgeOut, y = -BadgeLift)
                        .defaultMinSize(minWidth = BadgeSize, minHeight = BadgeSize)
                        .border(width = BadgeRing, color = colors.background01, shape = shape)
                        .padding(BadgeRing)
                        .background(color = colors.attention, shape = shape)
                        .padding(horizontal = space.space4),
                    contentAlignment = Alignment.Center,
                ) {
                    DsText(
                        text = waiting.toString(),
                        style = DsTheme.typography.captionNum,
                        color = colors.onAttention,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private val BadgeSize = 20.dp
private val BadgeRing = 2.dp
private val BadgeOut = 8.dp
private val BadgeLift = 6.dp

@DsAccentsPreview
@Composable
private fun Preview(@PreviewParameter(DsSubagentsKeyPreviewProvider::class) preview: DsSubagentsKeyPreview) {
    DsSubagentsKey(
        count = preview.count,
        waiting = preview.waiting,
        status = preview.status,
        contentDescription = "${preview.count} subagents",
        onOpen = {},
        density = preview.density,
    )
}
