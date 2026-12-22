package io.thernal.otto.features.sessions.api.domain.model

/** The latest thing Otto finished in the background on a computer; [route] is where its link lands. */
data class MachineEvent(
    val macId: String,
    val text: String,
    val route: String,
    val at: Long,
)
