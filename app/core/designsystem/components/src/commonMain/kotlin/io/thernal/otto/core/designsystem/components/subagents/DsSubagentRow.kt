package io.thernal.otto.core.designsystem.components.subagents

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.agentline.AgentLineTag
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.state.DsStateGlyph
import io.thernal.otto.core.designsystem.components.subagents.preview.DsSubagentRowPreview
import io.thernal.otto.core.designsystem.components.subagents.preview.DsSubagentRowPreviewProvider
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * One subagent in the subagents sheet: its state glyph, its [name] over what it does now ([line]), the [tag] when it
 * waits — amber for [DsState.Needs], red for [DsState.Failed], tonal otherwise ([tagState]) — and a chevron. A press
 * opens its chat.
 */
@Composable
fun DsSubagentRow(
    name: String,
    line: String,
    state: DsState,
    stateDescription: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    density: DsDensity = DsDensity.Touch,
    tag: String? = null,
    tagState: DsState? = null,
) {
    val space = DsTheme.space
    val typography = DsTheme.typography
    val isDesk = density == DsDensity.Desk

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(
                minHeight = if (isDesk) {
                    SubagentRowDesk
                } else {
                    SubagentRowTouch
                },
            )
            .clip(DsTheme.rounding.radiusSm)
            .pressable(onPress = onOpen, interactionSource = remember { MutableInteractionSource() })
            .padding(horizontal = space.space8),
        horizontalArrangement = Arrangement.spacedBy(space.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsStateGlyph(
            state = state,
            contentDescription = stateDescription,
            size = if (isDesk) {
                DsTheme.frame.glyphSmall
            } else {
                DsTheme.frame.glyph
            },
        )
        Column(modifier = Modifier.weight(1f)) {
            DsText(
                text = name,
                style = if (isDesk) {
                    typography.label
                } else {
                    typography.body
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            DsText(
                text = line,
                style = typography.caption,
                color = DsTheme.colors.content02,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (tag != null) {
            AgentLineTag(text = tag, state = tagState)
        }
        DsIcon(
            icon = Lucide.ChevronRight,
            contentDescription = null,
            size = DsTheme.size.iconSm,
            tint = DsTheme.colors.content02,
        )
    }
}

private val SubagentRowTouch = 64.dp
private val SubagentRowDesk = 52.dp

@DsAccentsPreview
@Composable
private fun Preview(@PreviewParameter(DsSubagentRowPreviewProvider::class) preview: DsSubagentRowPreview) {
    DsSubagentRow(
        name = preview.name,
        line = preview.line,
        state = preview.state,
        stateDescription = preview.state.name,
        onOpen = {},
        density = preview.density,
        tag = preview.tag,
        tagState = preview.state.takeIf { preview.tag != null },
    )
}
