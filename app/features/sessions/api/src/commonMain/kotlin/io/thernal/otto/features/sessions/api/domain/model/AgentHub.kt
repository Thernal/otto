package io.thernal.otto.features.sessions.api.domain.model

/** A repo an agent can open in; [isPresent] is `false` when it must be cloned from [remote] first. */
data class AgentHub(
    val hub: String,
    val name: String,
    val path: String,
    val remote: String?,
    val isPresent: Boolean,
    val account: String?,
)
