package io.thernal.otto.features.sessions.api.domain.model

/** Where an agent's cursor is on its screen: the column and the row from the top left. */
data class AgentScreenCursor(
    val x: Int,
    val y: Int,
)
