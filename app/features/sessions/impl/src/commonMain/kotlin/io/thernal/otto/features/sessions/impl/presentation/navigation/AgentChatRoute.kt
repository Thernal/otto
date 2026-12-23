package io.thernal.otto.features.sessions.impl.presentation.navigation

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.features.sessions.api.presentation.navigation.SessionAnchor

/** An agent's chat, at [anchor] when a link names one, else at its end: for an agent that has no terminal of Otto's. */
@Immutable
internal data class AgentChatRoute(
    val macId: String,
    val sessionId: String,
    val anchor: SessionAnchor? = null,
) : Route
