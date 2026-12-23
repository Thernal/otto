package io.thernal.otto.core.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * `/load/{macId}`: the points a computer's agents may hold and hold, Otto's starts held back (first to start first),
 * the memory, the disk, how busy the processors are ([cpu], 0–100) and the build slot. Every field is optional.
 */
@Serializable
data class LoadDto(
    val budget: Int? = null,
    val used: Int? = null,
    val holders: List<LoadHolderDto> = emptyList(),
    val queue: List<QueuedStartDto> = emptyList(),
    val memory: MemoryDto? = null,
    val disk: DiskDto? = null,
    val cpu: Int? = null,
    val slot: ResourceSlotDto? = null,
    val updatedAt: Long? = null,
)

@Serializable
data class LoadHolderDto(
    val sessionId: String,
    val points: Int,
)

/**
 * A start held back: [repo] is the repo's name, [parentName] (`for`) the parent agent's; [wait] is `budget`,
 * `account` or `memory`; [at], for `budget`, the points held at or under which it starts.
 */
@Serializable
data class QueuedStartDto(
    val name: String,
    val model: String? = null,
    val repo: String? = null,
    @SerialName("for")
    val parentName: String? = null,
    val wait: String? = null,
    val at: Int? = null,
)

/** [pressure] is `normal`, `warn` or `critical`. */
@Serializable
data class MemoryDto(
    val usedGb: Double,
    val totalGb: Double,
    val freePct: Int,
    val pressure: String,
    val swapGb: Double,
)

/** In gigabytes of 10⁹ bytes. */
@Serializable
data class DiskDto(
    val usedGb: Double,
    val totalGb: Double,
    val freePct: Int,
)
