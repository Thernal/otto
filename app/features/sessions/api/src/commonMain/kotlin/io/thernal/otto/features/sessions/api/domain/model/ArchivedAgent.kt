package io.thernal.otto.features.sessions.api.domain.model

/** A closed agent; [state] is the one it closed in, [hit] what a search matched. */
data class ArchivedAgent(
    val macId: String,
    val sessionId: String,
    val name: String?,
    val repo: AgentRepo?,
    val branch: String?,
    val model: String?,
    val openedAt: Long?,
    val closedAt: Long?,
    val tookMillis: Long?,
    val state: SessionState?,
    val result: String?,
    val checked: String?,
    val hit: String? = null,
)
