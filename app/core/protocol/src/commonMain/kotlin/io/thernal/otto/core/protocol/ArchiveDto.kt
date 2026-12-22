package io.thernal.otto.core.protocol

import kotlinx.serialization.Serializable

/**
 * `/archive/{macId}/{sessionId}`: a closed agent. [state] is the one it closed in; [took] milliseconds from [opened]
 * to [closed]; [result] what came of it and [checked] how that was verified. Every field is optional.
 */
@Serializable
data class ArchiveDto(
    val name: String? = null,
    val repo: AgentRepoDto? = null,
    val branch: String? = null,
    val model: String? = null,
    val permissionMode: String? = null,
    val opened: Long? = null,
    val closed: Long? = null,
    val took: Long? = null,
    val state: LiveState? = null,
    val result: String? = null,
    val checked: String? = null,
)
