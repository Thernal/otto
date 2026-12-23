package io.thernal.otto.features.sessions.impl.presentation.view.group.model

/**
 * What the page shows of the computer [macId]: the agents of the folder [path], [sessionId] first; without a folder that
 * session alone, which may be no agent of the owner's (Otto itself).
 */
data class GroupPlace(
    val macId: String,
    val path: String?,
    val title: String,
    val sessionId: String?,
)
