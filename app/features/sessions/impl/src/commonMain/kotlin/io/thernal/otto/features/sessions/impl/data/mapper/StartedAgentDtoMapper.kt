package io.thernal.otto.features.sessions.impl.data.mapper

import io.thernal.otto.core.protocol.AgentStartOutputDto
import io.thernal.otto.features.sessions.impl.domain.model.StartedAgent

internal fun AgentStartOutputDto.toStartedAgent(): StartedAgent {
    return StartedAgent(sessionId = sessionId, isCloning = isCloning)
}
