package io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper

import io.thernal.otto.features.sessions.impl.domain.model.AgentStart
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentState

/** What to open, as the chat shows it; the message is left out while the draft only opens the "/" menu. */
internal fun NewAgentState.toAgentStart(): AgentStart {
    return AgentStart(
        repo = repo?.name,
        path = path.takeIf { repo == null },
        isNew = isNew && repo == null,
        model = model,
        permissionMode = permissionMode,
        place = place,
        branch = branch,
        account = account,
        message = if (toSlashOptions().isEmpty()) {
            draft
        } else {
            ""
        },
    )
}
