package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.state.DsAgentState
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.protocol.AskDto
import io.thernal.otto.core.protocol.PointDto

/**
 * An agent as the column and its page show it: what it does or asks ([line]), the command it waits to run
 * ([command]), and the agents it started ([children], every one under it, flat; the column lists none of them).
 */
data class DeskAgentItem(
    val ref: DeskAgentRef,
    val name: String,
    val line: String,
    val branch: String,
    val age: String,
    val state: DsState,
    val stateWord: String,
    /** The state as the column's row and the agent's head say it (round 14): colour, mark and [stateWord]. */
    val agentState: DsAgentState = DsAgentState.Stopped,
    val repo: String,
    val path: String,
    val model: String? = null,
    val command: String? = null,
    val account: String? = null,
    val context: Int? = null,
    val parentName: String? = null,
    /** The agent that started it, when one did: the column lists no agent that has one. */
    val parent: DeskAgentRef? = null,
    /** The one word that says it waits (Question, Permission, Stuck, Failed), and the state that colours it. */
    val tag: String? = null,
    val tagState: DsState? = null,
    /** What a root shows when it waits for nothing itself but a subagent does: that one's [tag], here its note. */
    val liftedTag: String? = null,
    val liftedState: DsState? = null,
    val liftedAgentState: DsAgentState? = null,
    val liftedWord: String? = null,
    val liftedNote: String? = null,
    val isWorktree: Boolean = false,
    val isFromTerminal: Boolean = false,
    val children: List<DeskAgentItem> = emptyList(),
    /** The agents it started, and all those under it: [children] lists them only under the first of a chain. */
    val childCount: Int = 0,
    val descendantCount: Int = 0,
    /** Where it waits for the owner, and the open ask behind it. */
    val point: PointDto? = null,
    val ask: AskDto? = null,
    /** When its computer last wrote it: its transcript is read again on each change. */
    val updatedAt: Long = 0,
    /** When its last turn ended by itself while it rests since; [DeskAgents.marked] says if the owner has looked. */
    val finishedAt: Long? = null,
    /** Its turn runs: there is something to stop. */
    val isInTurn: Boolean = false,
) {
    val needsOwner: Boolean get() = state == DsState.Needs || state == DsState.Failed
}
