package io.thernal.otto.desktop.desk

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import io.thernal.otto.core.designsystem.components.agentline.DsAgentLine
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.repofolder.DsRepoFolder
import io.thernal.otto.core.designsystem.components.repofolder.DsRepoFolderCallbacks
import io.thernal.otto.core.designsystem.components.state.DsAgentState
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.desktop.layout.DeskLayout

/**
 * A folder or an agent of the tree; the agents another started are not rows. A folder says what its agents do together,
 * and a right click or a long press on it offers its name to change.
 */
@Composable
internal fun DeskTreeRow(
    row: DeskColumnRow,
    page: DeskPage,
    layout: DeskLayout,
    navigator: DeskNavigator,
    isCursor: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.deskCursor(isCursor)) {
        when (row) {
            is DeskColumnRow.Folder -> FolderRow(row.folder, layout, navigator)
            is DeskColumnRow.Agent -> AgentRow(row.agent, page, navigator)
            else -> Unit
        }
    }
}

@Composable
private fun FolderRow(
    folder: DeskFolder,
    layout: DeskLayout,
    navigator: DeskNavigator,
) {
    val need = folder.all.filter { it.needsOwner }.takeUnless { folder.isOffline }.orEmpty()
    val count = folder.agents.size
    val state = folder.state
    ContextMenuArea(
        items = {
            listOf(
                ContextMenuItem("Rename folder…") { navigator.renameFolder(folder) },
                ContextMenuItem(if (navigator.isAnyFolderOpen) "Collapse all folders" else "Expand all folders") {
                    navigator.toggleAllFolders()
                },
            )
        },
    ) {
        DsRepoFolder(
            name = folder.name,
            path = null,
            count = count,
            isOpen = folder.key !in layout.folded,
            toggleLabel = "Fold or unfold ${folder.name}",
            countDescription = "$count agents",
            callbacks = DsRepoFolderCallbacks(
                onToggle = { navigator.open(DeskColumnRow.Folder(folder)) },
                onLongPress = { navigator.renameFolder(folder) },
            ),
            modifier = Modifier.alpha(if (folder.isOffline) STALE else 1f),
            density = DsDensity.Desk,
            state = state,
            stateDescription = when {
                need.size > 1 -> "${need.size} inside need you"
                state == null -> null
                else -> folder.stateWord(state)
            },
            longPressLabel = "Rename ${folder.name}",
            tag = if (need.size > 1) "${need.size} waiting" else need.firstOrNull()?.tag,
            tagState = if (need.size > 1) DsState.Needs else need.firstOrNull()?.tagState,
        )
    }
}

@Composable
private fun AgentRow(
    agent: DeskAgentItem,
    page: DeskPage,
    navigator: DeskNavigator,
) {
    val isStale = navigator.isOffline(agent.ref)
    val isLifted = agent.tag == null && agent.liftedAgentState != null
    DsAgentLine(
        name = agent.name,
        state = when {
            isStale -> DsAgentState.Offline
            isLifted -> agent.liftedAgentState ?: agent.agentState
            else -> agent.agentState
        },
        word = when {
            isStale -> "Offline"
            isLifted -> agent.liftedWord ?: agent.stateWord
            else -> agent.stateWord
        },
        onPress = { navigator.openAgent(agent.ref) },
        density = DsDensity.Desk,
        detail = when {
            isLifted -> agent.liftedNote
            agent.agentState in setOf(DsAgentState.Stopped, DsAgentState.Done, DsAgentState.Finished) ->
                listOf(agent.age, agent.line).filter { it.isNotBlank() }
                .joinToString(" · ")
            else -> agent.line
        }?.takeIf { it.isNotBlank() },
        isCurrent = page == DeskPage.Agent(agent.ref),
    )
}

/** What a folder's [state] is called aloud: the waiting agent's own word when one waits. */
private fun DeskFolder.stateWord(state: DsState): String = when (state) {
    DsState.Needs, DsState.Failed -> all.firstOrNull { it.state == state }?.stateWord ?: "Needs you"
    DsState.Working -> "Working"
    DsState.Done -> "Done"
    DsState.Finished -> "Finished"
    DsState.Offline -> "Offline"
    DsState.Pending -> "Pending"
    DsState.Queued -> "Queued"
    DsState.Idle, DsState.Stopped -> "Idle"
}

private const val STALE = 0.6f
