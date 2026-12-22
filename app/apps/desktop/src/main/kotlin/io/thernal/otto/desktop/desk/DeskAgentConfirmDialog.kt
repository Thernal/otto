package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.density.DsDensity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.choices.DsChoice
import io.thernal.otto.core.designsystem.components.choices.DsRadioRows
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.persistentListOf

/**
 * Asked before an agent is cleared or closed: it says what happens and what stays — for closing, the folder's state once
 * [gitStatus] reads it, and whether the agents it started close too. ↩ confirms.
 */
@Composable
internal fun DeskAgentConfirmDialog(
    agent: DeskAgentItem,
    isClose: Boolean,
    gitStatus: suspend () -> String?,
    onConfirm: (isClosingChildren: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    // Not read is not told: the question says what stays all the same.
    val status by produceState<String?>(null, agent.ref, isClose) { value = if (isClose) gitStatus() else null }
    var isClosingChildren by remember(agent.ref) { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(agent.ref) {
        withFrameNanos {}
        focus.requestFocus()
    }
    val word = if (isClose) "Close" else "Clear"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DsText(text = "$word ${agent.name}?", style = DsTheme.typography.heading) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(DsTheme.space.space8)) {
                agent.confirmLines(isClose, status).forEach { line -> DsText(text = line) }
                if (isClose && agent.childCount > 0) {
                    val title = if (agent.childCount == 1) "The agent it started" else "Its ${agent.childCount} agents"
                    val closed = if (agent.descendantCount == 1) {
                        "Its branch stays"
                    } else {
                        "All ${agent.descendantCount} under it close; branches stay"
                    }
                    DsText(text = title, style = DsTheme.typography.label)
                    DsRadioRows(
                        description = title,
                        choices = persistentListOf(
                            DsChoice(text = "Keep them running", detail = "They report to Otto"),
                            DsChoice(text = "Close them too", detail = closed),
                        ),
                        selected = if (isClosingChildren) 1 else 0,
                        onSelect = { isClosingChildren = it == 1 },
                        density = DsDensity.Desk,
                    )
                }
            }
        },
        confirmButton = {
            DsButton(
                onClick = { onConfirm(isClose && isClosingChildren) },
                modifier = Modifier.focusRequester(focus),
                size = DsButtonSize.small,
            ) {
                DsText(text = word)
            }
        },
        dismissButton = {
            DsButton(onClick = onDismiss, emphasis = DsButtonEmphasis.quiet, size = DsButtonSize.small) { DsText(text = "Cancel") }
        },
        containerColor = DsTheme.colors.background02,
    )
}
