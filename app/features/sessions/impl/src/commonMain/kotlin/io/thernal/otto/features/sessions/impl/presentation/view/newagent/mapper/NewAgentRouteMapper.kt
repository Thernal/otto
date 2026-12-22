package io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper

import io.thernal.otto.features.sessions.api.presentation.navigation.NewAgentSharedRoute
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartModel
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPlace
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentState

/** What the chat opens with: the route's computer and folder; a branch it names means a worktree on it. */
internal fun NewAgentSharedRoute.toNewAgentState(): NewAgentState {
    val named = model
    return NewAgentState(
        macId = macId,
        path = path,
        branch = branch.orEmpty(),
        place = if (branch == null) {
            AgentStartPlace.Auto
        } else {
            AgentStartPlace.Worktree
        },
        // "Sonnet 5.5" and "claude-sonnet-5-5" are both Sonnet; one not offered starts as a new agent does.
        model = AgentStartModel.entries.firstOrNull { offered ->
            named?.contains(other = offered.name, ignoreCase = true) == true
        } ?: AgentStartModel.Opus,
    )
}
