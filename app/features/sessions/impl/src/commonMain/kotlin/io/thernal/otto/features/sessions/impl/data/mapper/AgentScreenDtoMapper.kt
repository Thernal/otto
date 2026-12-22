package io.thernal.otto.features.sessions.impl.data.mapper

import io.thernal.otto.core.protocol.ScreenDto
import io.thernal.otto.features.sessions.api.domain.model.AgentScreen
import io.thernal.otto.features.sessions.api.domain.model.AgentScreenCursor

internal fun ScreenDto.toAgentScreen(
    macId: String,
    sessionId: String,
): AgentScreen {
    return AgentScreen(
        macId = macId,
        sessionId = sessionId,
        text = text,
        cols = cols,
        rows = rows,
        at = at,
        cursor = cursor?.let { cursor -> AgentScreenCursor(x = cursor.x, y = cursor.y) },
        back = back ?: 0,
    )
}
