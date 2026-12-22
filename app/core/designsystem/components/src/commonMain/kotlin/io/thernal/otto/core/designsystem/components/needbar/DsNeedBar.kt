package io.thernal.otto.core.designsystem.components.needbar

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * How many need you, above the agents: the count on an amber disc, the words ("agents need you") and Open at the
 * end, on the attention container. The whole card is one press that opens the oldest; [description] names that
 * press for a screen reader, which reads the card's words as one.
 */
@Composable
fun DsNeedBar(
    count: Int,
    text: String,
    openLabel: String,
    description: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val space = DsTheme.space
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val medium = DsTheme.typography.weights.medium

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = space.space12, top = space.space4, end = space.space12, bottom = space.space12)
            .clip(DsTheme.rounding.radiusMd)
            .background(colors.attentionBg)
            .pressable(
                interactionSource = remember { MutableInteractionSource() },
                onPress = onOpen,
                label = description,
            )
            .defaultMinSize(minHeight = DsTheme.size.targetMin)
            .padding(start = space.space12, end = space.space8),
        horizontalArrangement = Arrangement.spacedBy(space.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = DsTheme.frame.tag)
                .height(DsTheme.frame.tag)
                .clip(DsTheme.rounding.radiusPill)
                .background(colors.attention)
                .padding(horizontal = space.space6),
            contentAlignment = Alignment.Center,
        ) {
            DsText(
                text = count.toString(),
                style = typography.captionNum.copy(fontWeight = medium),
                color = colors.onAttention,
            )
        }
        DsText(
            text = text,
            modifier = Modifier.weight(1f),
            style = typography.label.copy(fontWeight = medium),
            color = colors.attention,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(space.space2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DsText(text = openLabel, style = typography.label.copy(fontWeight = medium), color = colors.attention)
            DsIcon(
                icon = Lucide.ChevronRight,
                contentDescription = null,
                size = DsTheme.size.iconSm,
                tint = colors.attention,
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    DsNeedBar(
        count = 4,
        text = "agents need you",
        openLabel = "Open",
        description = "Open the oldest",
        onOpen = {},
    )
}
