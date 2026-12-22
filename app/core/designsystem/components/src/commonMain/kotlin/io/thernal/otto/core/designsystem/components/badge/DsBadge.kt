package io.thernal.otto.core.designsystem.components.badge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewParameter
import io.thernal.otto.core.designsystem.components.badge.preview.DsBadgePreviewProvider
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * Material's badge, in a [tone]: quiet (the neutral ink, unread or waiting) or attention (amber, needs you); never
 * red. With [count], the large one: how many are waiting, a pill that is a circle
 * for one digit; more than 99 shows as 99+. With none, the small one: a dot that says something is new, no number
 * beside another. A screen reader gets [contentDescription]; with none the badge is silent and the thing it sits on
 * describes it.
 */
@Composable
fun DsBadge(
    modifier: Modifier = Modifier,
    count: Int? = null,
    contentDescription: String? = null,
    tone: DsBadgeTone = DsBadgeTone.Quiet,
) {
    val colors = DsTheme.colors
    val container = when (tone) {
        DsBadgeTone.Quiet -> colors.content02
        DsBadgeTone.Attention -> colors.attention
    }
    val ink = when (tone) {
        DsBadgeTone.Quiet -> colors.background01
        DsBadgeTone.Attention -> colors.onAttention
    }
    val semantics = Modifier.clearAndSetSemantics {
        contentDescription?.let { description -> this.contentDescription = description }
    }

    if (count == null) {
        Box(
            modifier = modifier
                .then(semantics)
                .size(DsTheme.size.badgeDot)
                .background(color = container, shape = DsTheme.rounding.radiusPill),
        )
        return
    }
    val typography = DsTheme.typography
    val side = DsTheme.frame.glyphSmall
    val text = if (count > MAX_COUNT) {
        "$MAX_COUNT+"
    } else {
        count.toString()
    }

    Row(
        modifier = modifier
            .then(semantics)
            .defaultMinSize(minWidth = side, minHeight = side)
            .background(color = container, shape = DsTheme.rounding.radiusPill)
            .padding(horizontal = DsTheme.space.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsText(
            text = text,
            modifier = Modifier.weight(weight = 1f, fill = false),
            style = typography.captionNum.copy(fontWeight = typography.weights.medium),
            color = ink,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

private const val MAX_COUNT = 99

@DsPreview
@Composable
private fun Preview(@PreviewParameter(DsBadgePreviewProvider::class) tone: DsBadgeTone) {
    Row {
        DsBadge(count = 1, tone = tone)
        DsBadge(modifier = Modifier.padding(start = DsTheme.space.space8), count = 12, tone = tone)
        DsBadge(modifier = Modifier.padding(start = DsTheme.space.space8), count = 120, tone = tone)
        DsBadge(modifier = Modifier.padding(start = DsTheme.space.space8), tone = tone)
    }
}
