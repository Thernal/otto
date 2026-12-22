package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.state.DsAgentState
import io.thernal.otto.core.designsystem.components.state.DsState

/**
 * The agents with the turns the owner has not looked at marked finished, in green,:
 * [seen] is, by agent key, the end of the last turn whose chat was looked at. Only the agents the column lists are
 * marked — a subagent's turns are its parent's business.
 */
internal fun DeskAgents.marked(seen: Map<String, Long>): DeskAgents {
    val folders = folders.map { folder ->
        val agents = folder.agents.map { agent -> if (agent.isUnseenIn(seen)) agent.asFinished() else agent }
        if (agents == folder.agents) folder else folder.copy(agents = agents)
    }
    return copy(folders = folders)
}

/** Its last turn ended after the one the owner last looked at. */
internal fun DeskAgentItem.isUnseenIn(seen: Map<String, Long>): Boolean {
    val finishedAt = finishedAt ?: return false
    return finishedAt > (seen[ref.key] ?: 0L)
}

private fun DeskAgentItem.asFinished(): DeskAgentItem =
    copy(state = DsState.Finished, agentState = DsAgentState.Finished, stateWord = "Finished")
