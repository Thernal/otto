package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.subagents.DsSubagentsStatus

/** What the head's subagents key says: how many, how many wait, its fill and its spoken description. */
data class DeskSubagentsKey(
    val count: Int,
    val waiting: Int,
    val status: DsSubagentsStatus,
    val description: String,
)

/** The key for an agent's direct [this] subagents; `null` when it has none. */
internal fun List<DeskAgentItem>.toSubagentsKey(): DeskSubagentsKey? {
    if (isEmpty()) {
        return null
    }
    val waiting = filter { it.needsOwner }
    val running = count { it.state in setOf(DsState.Working, DsState.Pending, DsState.Queued) }
    val done = count { it.state == DsState.Done }
    val idle = size - waiting.size - running - done
    val title = if (size == 1) "1 subagent" else "$size subagents"
    return when {
        waiting.isNotEmpty() -> DeskSubagentsKey(
            count = size,
            waiting = waiting.size,
            status = DsSubagentsStatus.Waiting,
            description = "$title — " + when {
                waiting.size > 1 -> "${waiting.size} need you"
                waiting.single().state == DsState.Failed -> "${waiting.single().name} failed"
                else -> "${waiting.single().name} asks you"
            },
        )
        running > 0 -> DeskSubagentsKey(
            count = size,
            waiting = 0,
            status = DsSubagentsStatus.Running,
            description = "$title — " + listOf("$running running", "$idle idle".takeIf { idle > 0 }, "$done done".takeIf { done > 0 })
                .filterNotNull().joinToString(" · "),
        )
        else -> DeskSubagentsKey(
            count = size,
            waiting = 0,
            status = DsSubagentsStatus.Done,
            description = "$title — " + if (idle == 0) "all done" else listOf("$idle idle", "$done done".takeIf { done > 0 })
                .filterNotNull().joinToString(" · "),
        )
    }
}
