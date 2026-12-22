package io.thernal.otto.core.designsystem.components.agentline

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.state.DsAgentState
import io.thernal.otto.core.designsystem.components.state.DsStateSaid
import io.thernal.otto.core.designsystem.components.state.isFaded
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * An agent in a list of agents: a colour edge at its start, its [name], and a second line that starts with its
 * [state] said — mark and [word] — then the [detail]: what it does, asks or ended on. A closed agent, or one on an
 * offline computer, fades. [isCurrent] marks the row whose chat is open; [onLongPress] with its [longPressLabel] opens
 * the agent's info.
 */
@Composable
fun DsAgentLine(
    name: String,
    state: DsAgentState,
    word: String,
    onPress: () -> Unit,
    modifier: Modifier = Modifier,
    density: DsDensity = DsDensity.Touch,
    detail: String? = null,
    isCurrent: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    longPressLabel: String? = null,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val isDesk = density == DsDensity.Desk

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = space.space4)
            .height(IntrinsicSize.Min)
            .defaultMinSize(minHeight = DsTheme.frame.rowWorker)
            .clip(DsTheme.rounding.radiusSm)
            .background(
                if (isCurrent) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    Color.Transparent
                },
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(),
                role = Role.Button,
                onLongClickLabel = longPressLabel,
                onLongClick = onLongPress,
                onClick = onPress,
            )
            .semantics { selected = isCurrent }
            .padding(
                start = space.space8,
                top = space.space8,
                end = if (isDesk) {
                    space.space8
                } else {
                    space.space12
                },
                bottom = space.space8,
            ),
        horizontalArrangement = Arrangement.spacedBy(space.space10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AgentLineEdge(state = state)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(space.space2),
        ) {
            DsText(
                text = name,
                style = typography.body,
                color = if (state.isFaded) {
                    colors.content02
                } else {
                    colors.content01
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(space.space4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DsStateSaid(state = state, word = word)
                if (!detail.isNullOrBlank()) {
                    DsText(text = SEPARATOR, style = typography.label, color = colors.content03, maxLines = 1)
                    DsText(
                        text = detail,
                        modifier = Modifier.weight(weight = 1f, fill = false),
                        style = typography.label,
                        color = colors.content02,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private const val SEPARATOR = "·"

@DsAccentsPreview
@Composable
private fun Preview() {
    Column {
        DsAgentLine(
            name = "Notification taps",
            state = DsAgentState.Working,
            word = "Working",
            onPress = {},
            detail = "Running the app tests",
            isCurrent = true,
        )
        DsAgentLine(
            name = "Desk list keys",
            state = DsAgentState.Asks,
            word = "Asks you",
            onPress = {},
            detail = "Which key opens an agent: ↩ or O?",
        )
        DsAgentLine(
            name = "Tablet layout",
            state = DsAgentState.Stopped,
            word = "Idle",
            onPress = {},
            detail = "12 min ago · two panes from 840 dp",
        )
        DsAgentLine(name = "Session registry", state = DsAgentState.Permission, word = "Permission", onPress = {})
        DsAgentLine(name = "Daemon tests", state = DsAgentState.Failed, word = "Failed", onPress = {})
        DsAgentLine(name = "Icon sweep", state = DsAgentState.Done, word = "Done", onPress = {})
        DsAgentLine(
            name = "Round 13 screens",
            state = DsAgentState.Closed,
            word = "Closed",
            onPress = {},
            density = DsDensity.Desk,
            detail = "11:20 · 14 screens drawn",
        )
    }
}
