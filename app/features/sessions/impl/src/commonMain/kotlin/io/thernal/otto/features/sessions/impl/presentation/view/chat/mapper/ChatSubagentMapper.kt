package io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper

import io.thernal.otto.core.designsystem.components.subagents.DsSubagentsStatus
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatSubagent

/** Whether a subagent in this state needs the owner: it asks, waits for permission, is stuck or failed. */
internal fun SessionState.isWaiting(): Boolean {
    return when (this) {
        SessionState.Asks, SessionState.Permission, SessionState.Stuck, SessionState.Failed -> true
        SessionState.Working, SessionState.Pending, SessionState.Idle, SessionState.Done -> false
    }
}

/** How many of the subagents wait for the owner. */
internal fun List<ChatSubagent>.waitingCount(): Int {
    return count { subagent -> subagent.state.isWaiting() }
}

/** How many of the subagents work, or wait to go on. */
internal fun List<ChatSubagent>.runningCount(): Int {
    return count { subagent -> subagent.state == SessionState.Working || subagent.state == SessionState.Pending }
}

/** The head key's look: amber while one waits, tonal while one works, quiet when none does. */
internal fun List<ChatSubagent>.toSubagentsStatus(): DsSubagentsStatus {
    return when {
        waitingCount() > 0 -> DsSubagentsStatus.Waiting
        runningCount() > 0 -> DsSubagentsStatus.Running
        else -> DsSubagentsStatus.Done
    }
}
