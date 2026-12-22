package io.thernal.otto.features.sessions.api.domain.model

/** Whether the agent reported its load or the daemon estimated it. */
enum class AgentLoadSource {
    Reported,
    Estimated,
}
