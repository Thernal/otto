package io.thernal.otto.features.sessions.api.domain.model

/** The points an agent holds and a few words why. */
data class AgentLoad(
    val points: Int,
    val word: String,
    val source: AgentLoadSource,
    val at: Long,
)
