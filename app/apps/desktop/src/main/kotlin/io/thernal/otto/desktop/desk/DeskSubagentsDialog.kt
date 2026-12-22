package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.subagents.DsSubagentRow
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The agents [parent] started, waiting first: "Subagents / Started by <parent>". A row opens that agent's chat, whose
 * back key returns here.
 */
@Composable
internal fun DeskSubagentsDialog(
    parent: DeskAgentItem,
    subagents: List<DeskAgentItem>,
    onOpen: (DeskAgentRef) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(modifier = Modifier.width(DIALOG_WIDTH), verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    DsText(text = "Subagents", style = DsTheme.typography.heading)
                    DsText(
                        text = "Started by ${parent.name}",
                        style = DsTheme.typography.caption,
                        color = DsTheme.colors.content02,
                    )
                }
                DsIconButton(
                    icon = Lucide.X,
                    contentDescription = "Close",
                    onClick = onDismiss,
                    emphasis = DsButtonEmphasis.quiet,
                    size = DsButtonSize.small,
                    density = DsDensity.Desk,
                    tooltip = "Close  Esc",
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.width(DIALOG_WIDTH).heightIn(max = DIALOG_HEIGHT).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DsTheme.space.space2),
            ) {
                subagents.forEach { agent ->
                    DsSubagentRow(
                        name = agent.name,
                        line = agent.line.ifBlank { agent.stateWord },
                        state = agent.state,
                        stateDescription = agent.stateWord,
                        onOpen = { onOpen(agent.ref) },
                        density = DsDensity.Desk,
                        tag = agent.tag,
                        tagState = agent.tagState,
                    )
                }
            }
        },
        confirmButton = {},
        containerColor = DsTheme.colors.background02,
    )
}

private val DIALOG_WIDTH = 420.dp
private val DIALOG_HEIGHT = 420.dp
