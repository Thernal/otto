package io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper

import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAgent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatSubagent
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.TimeZone

/** [sessions] are every computer's, where the agent's parent and children are found. */
internal fun LiveSession.toChatAgent(
    sessions: List<LiveSession>,
    timeZone: TimeZone,
): ChatAgent {
    val mates = sessions.filter { session -> session.macId == macId }
    val startedAt = since ?: updatedAt
    return ChatAgent(
        name = displayName(),
        state = state,
        repo = repo?.name ?: project,
        path = repo?.path ?: cwd,
        branch = branch,
        isWorktree = worktree != null,
        model = model,
        account = alias,
        context = context,
        parentId = parentId,
        parentName = mates.firstOrNull { session -> session.id == parentId }?.displayName(),
        childCount = mates.count { session -> session.parentId == id },
        descendantCount = mates.countDescendants(id),
        lastLine = lastLine,
        since = startedAt,
        sinceTime = startedAt.toChatTime(timeZone = timeZone),
        point = point,
        about = about,
        isInBackground = isInBackground,
        subagents = mates
            .filter { session -> session.parentId == id }
            .map { session ->
                ChatSubagent(
                    id = session.id,
                    name = session.displayName(),
                    state = session.state,
                    line = session.about ?: session.lastLine,
                )
            }
            .sortedBy { subagent -> subagent.state.rank() }
            .toImmutableList(),
    )
}

/** The agents [id] started, and those they started in turn. */
private fun List<LiveSession>.countDescendants(id: String): Int {
    val found = mutableSetOf(id)
    var parents = listOf(id)
    while (parents.isNotEmpty()) {
        parents = filter { session -> session.parentId in parents && found.add(session.id) }
            .map { session -> session.id }
    }
    return found.size - 1
}

private fun LiveSession.displayName(): String {
    return name ?: title ?: project
}

/** The order of the subagents sheet: what waits for the owner first, then what works, then idle, then done. */
private fun SessionState.rank(): Int {
    return when (this) {
        SessionState.Asks, SessionState.Permission, SessionState.Stuck, SessionState.Failed -> RANK_WAITS
        SessionState.Working, SessionState.Pending -> RANK_WORKS
        SessionState.Idle -> RANK_IDLE
        SessionState.Done -> RANK_DONE
    }
}

private const val RANK_WAITS = 0
private const val RANK_WORKS = 1
private const val RANK_IDLE = 2
private const val RANK_DONE = 3
