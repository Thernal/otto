package io.thernal.otto.features.sessions.api.domain.model

/** A repo of the vault hub [hub], [name] as a person reads it; [path] is its checkout. */
data class AgentRepo(
    val hub: String,
    val name: String,
    val path: String,
)
