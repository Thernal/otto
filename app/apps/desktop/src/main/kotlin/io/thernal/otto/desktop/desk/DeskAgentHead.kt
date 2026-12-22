package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.CircleStop
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.state.DsStateSaid
import io.thernal.otto.core.designsystem.components.subagents.DsSubagentsKey
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.coroutines.launch

/**
 * An agent's head: its name, its state and model; the stop key while it works, the subagents key when it started any,
 * and ⋯ with Clear and Close. A subagent's head leads back to its [parent] and says who started it.
 */
@Composable
internal fun DeskAgentHead(
    agent: DeskAgentItem,
    chat: DeskAgentChat,
    actions: DeskActions,
    ui: DeskUi,
    modifier: Modifier = Modifier,
    parent: DeskAgentItem? = null,
    subagents: List<DeskAgentItem> = emptyList(),
) {
    val colors = DsTheme.colors
    val scope = rememberCoroutineScope()
    Row(
        modifier = modifier.fillMaxWidth().height(DsTheme.frame.barTop).padding(horizontal = DsTheme.space.space16),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (parent != null) {
            DsIconButton(
                icon = Lucide.ArrowLeft,
                contentDescription = "Back to ${parent.name}",
                onClick = {
                    ui.subagents = parent.ref
                    actions.onPage(DeskPage.Agent(parent.ref))
                },
                emphasis = DsButtonEmphasis.quiet,
                size = DsButtonSize.small,
                density = DsDensity.Desk,
                tooltip = "Back to ${parent.name}  Esc",
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            DsText(
                text = agent.name,
                style = DsTheme.typography.heading,
                color = colors.content01,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space4), verticalAlignment = Alignment.CenterVertically) {
                // The state said as the agent rows say it: its mark and word, then the model or who started it.
                DsStateSaid(state = agent.agentState, word = agent.stateWord, style = DsTheme.typography.caption)
                DsText(
                    text = if (parent != null) {
                        "· started by ${parent.name}"
                    } else {
                        agent.model?.let { model -> "· $model" }.orEmpty()
                    },
                    style = DsTheme.typography.caption,
                    color = colors.content02,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (agent.isInTurn || chat.isStopping) {
            DeskTip(text = "Stop its turn  ${DeskChords.Stop.label()}") {
                DsButton(
                    onClick = { scope.launch { actions.agent.onStop(agent) } },
                    emphasis = DsButtonEmphasis.quiet.copy(content = colors.content02),
                    size = DsButtonSize.small,
                    isBusy = chat.isStopping,
                ) {
                    DsIcon(icon = Lucide.CircleStop, contentDescription = null, size = DsTheme.size.iconMd)
                    DsText(text = "Stop", style = DsTheme.typography.label.copy(fontWeight = DsTheme.typography.weights.medium))
                }
            }
        }
        subagents.toSubagentsKey()?.let { key ->
            DsSubagentsKey(
                count = key.count,
                waiting = key.waiting,
                status = key.status,
                contentDescription = key.description,
                onOpen = { ui.subagents = agent.ref },
                density = DsDensity.Desk,
            )
        }
        HeadKey(text = "Clear", tip = "Clear — it starts fresh  ${DeskChords.Clear.label()}", isEnabled = !chat.isActing) {
            ui.confirm = DeskAgentConfirm(agent.ref, isClose = false)
        }
        HeadKey(text = "Close", tip = "Close — to the archive  ${DeskChords.Close.label()}", isEnabled = !chat.isActing) {
            ui.confirm = DeskAgentConfirm(agent.ref, isClose = true)
        }
    }
}

/** A quiet text key at the end of the head: Clear, Close. */
@Composable
private fun HeadKey(
    text: String,
    tip: String,
    isEnabled: Boolean,
    onClick: () -> Unit,
) {
    DeskTip(text = tip) {
        DsButton(
            onClick = onClick,
            emphasis = DsButtonEmphasis.quiet.copy(content = DsTheme.colors.content02),
            size = DsButtonSize.small,
            enabled = isEnabled,
        ) {
            DsText(text = text, style = DsTheme.typography.label.copy(fontWeight = DsTheme.typography.weights.medium))
        }
    }
}
