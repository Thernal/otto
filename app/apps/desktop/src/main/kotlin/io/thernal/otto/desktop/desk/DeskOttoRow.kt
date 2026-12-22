package io.thernal.otto.desktop.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import io.thernal.otto.core.designsystem.components.badge.DsBadgeTone
import io.thernal.otto.core.designsystem.components.badge.DsBadge
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.state.DsStateGlyph
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * Otto first in the column: its mark, its computer and last word, a glyph while it works, how many of its questions
 * wait for an answer, and its key.
 */
@Composable
internal fun DeskOttoRow(
    desk: DeskState,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val fill = if (isSelected) colors.background03 else colors.background05
    Row(
        modifier = Modifier
            .padding(horizontal = space.space8, vertical = space.space4)
            .then(modifier)
            .fillMaxWidth()
            .clip(DsTheme.rounding.radiusSm)
            .background(fill)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { selected = isSelected }
            .clickable(onClickLabel = "Open Otto", onClick = onClick)
            .padding(horizontal = space.space8, vertical = space.space8),
        horizontalArrangement = Arrangement.spacedBy(space.space10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(DsTheme.frame.keyDesk).clip(CircleShape).background(colors.background03),
            contentAlignment = Alignment.Center,
        ) {
            DsIcon(icon = Lucide.Sparkles, contentDescription = null, size = DsTheme.size.iconSm, tint = colors.content01)
        }
        Column(modifier = Modifier.weight(1f)) {
            DsText(text = "Otto", style = typography.label.copy(fontWeight = typography.weights.medium), maxLines = 1)
            val said = if (desk.isStale) "Offline" else desk.otto.line.lineSequence().first()
            DsText(
                text = listOf(desk.mac.name, said).filter { it.isNotBlank() }.joinToString(" · "),
                style = typography.caption,
                color = colors.content02,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (desk.otto.state != DsState.Idle && !(desk.otto.state == DsState.Needs && desk.waiting.isNotEmpty())) {
            DsStateGlyph(state = desk.otto.state, contentDescription = desk.otto.description)
        }
        DeskKeyChip(text = DeskChords.Otto.label())
        if (desk.waiting.isNotEmpty()) {
            DsBadge(
                count = desk.waiting.size,
                contentDescription = "${desk.waiting.size} waiting for your answer",
                tone = DsBadgeTone.Attention,
            )
        }
    }
}
