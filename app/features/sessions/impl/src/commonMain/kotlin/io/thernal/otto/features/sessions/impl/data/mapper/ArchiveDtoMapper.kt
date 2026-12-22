package io.thernal.otto.features.sessions.impl.data.mapper

import io.thernal.otto.core.protocol.ArchiveDto
import io.thernal.otto.core.protocol.ArchiveHitDto
import io.thernal.otto.features.sessions.api.domain.model.ArchivedAgent

internal fun ArchiveDto.toArchivedAgent(
    macId: String,
    sessionId: String,
): ArchivedAgent {
    return ArchivedAgent(
        macId = macId,
        sessionId = sessionId,
        name = name,
        repo = repo?.toAgentRepo(),
        branch = branch,
        model = model,
        openedAt = opened,
        closedAt = closed,
        tookMillis = took,
        state = state?.toSessionState(),
        result = result,
        checked = checked,
    )
}

/** One result of `archiveSearch` on the computer [macId]. */
internal fun ArchiveHitDto.toArchivedAgent(macId: String): ArchivedAgent {
    return ArchivedAgent(
        macId = macId,
        sessionId = sessionId,
        name = name,
        repo = repo?.toAgentRepo(),
        branch = branch,
        model = model,
        openedAt = opened,
        closedAt = closed,
        tookMillis = took,
        state = state?.toSessionState(),
        result = result,
        checked = checked,
        hit = hit,
    )
}
