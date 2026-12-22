package io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper

import io.thernal.otto.core.designsystem.components.state.DsAgentState
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.features.sessions.api.domain.model.SessionState

/** The glyph an agent's state is drawn with: a session that [isEnded], or is not reported yet, is a stopped one. */
internal fun SessionState?.toDsState(isEnded: Boolean): DsState {
    if (isEnded) {
        return DsState.Stopped
    }
    return when (this) {
        SessionState.Asks, SessionState.Permission, SessionState.Stuck -> DsState.Needs
        SessionState.Working -> DsState.Working
        SessionState.Pending -> DsState.Pending
        SessionState.Idle -> DsState.Idle
        SessionState.Done -> DsState.Done
        SessionState.Failed -> DsState.Failed
        null -> DsState.Stopped
    }
}

/** The state as the chat's head says it: a session that [isEnded], or is not reported yet, is a closed one. */
internal fun SessionState?.toDsAgentState(isEnded: Boolean): DsAgentState {
    if (isEnded) {
        return DsAgentState.Closed
    }
    return when (this) {
        SessionState.Working -> DsAgentState.Working
        SessionState.Pending -> DsAgentState.Pending
        SessionState.Asks -> DsAgentState.Asks
        SessionState.Permission -> DsAgentState.Permission
        SessionState.Stuck -> DsAgentState.Stuck
        SessionState.Idle -> DsAgentState.Stopped
        SessionState.Done -> DsAgentState.Done
        SessionState.Failed -> DsAgentState.Failed
        null -> DsAgentState.Closed
    }
}
