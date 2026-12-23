package io.thernal.otto.features.sessions.impl.presentation.view.group.model

/**
 * What the page shows of the computer [macId]: the agents of [project], [sessionId] first; without a project those of
 * the one that session is in, or, [isAlone], that session alone, which may be no agent of the owner's (Otto itself).
 */
data class GroupPlace(
    val macId: String,
    val sessionId: String?,
    val project: String? = null,
    val title: String = "",
    val isAlone: Boolean = false,
)
