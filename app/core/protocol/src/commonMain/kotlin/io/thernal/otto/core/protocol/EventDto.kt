package io.thernal.otto.core.protocol

import kotlinx.serialization.Serializable

/** `/events/{macId}`: the latest thing Otto finished in the background; a [kind] other than `ready` is ignored. */
@Serializable
data class EventDto(
    val kind: String,
    val text: String,
    val route: String,
    val at: Long,
)
