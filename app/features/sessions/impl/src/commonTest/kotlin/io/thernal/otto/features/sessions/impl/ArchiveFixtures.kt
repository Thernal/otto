package io.thernal.otto.features.sessions.impl

import io.thernal.otto.features.sessions.api.domain.model.AgentRepo
import io.thernal.otto.features.sessions.api.domain.model.ArchivedAgent
import io.thernal.otto.features.sessions.api.domain.model.SessionState

internal fun archived(
    sessionId: String,
    macId: String = "on",
    closedAt: Long = 0,
    branch: String? = "feat/push-route",
    model: String? = "Sonnet 5.5",
    hit: String? = null,
): ArchivedAgent {
    return ArchivedAgent(
        macId = macId,
        sessionId = sessionId,
        name = "Push routes",
        repo = AgentRepo(hub = "Otto", name = "Otto · mac", path = "~/Desktop/Projects/Otto/mac"),
        branch = branch,
        model = model,
        openedAt = null,
        closedAt = closedAt,
        tookMillis = 3_120_000,
        state = SessionState.Done,
        result = "Every push carries a route.",
        checked = "cargo test — 22 pass",
        hit = hit,
    )
}
