package io.thernal.otto.features.sessions.impl.domain.model

/** [sessionId] is the agent that opened; [isCloning] while its repo is fetched first, after which it opens by itself. */
data class StartedAgent(
    val sessionId: String?,
    val isCloning: Boolean,
)
