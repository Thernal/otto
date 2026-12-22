package io.thernal.otto.features.sessions.api.domain.model

/** What a computer's agents hold of its budget, Otto's starts held back (first to start first), memory and build slot. */
data class MachineLoad(
    val macId: String,
    val budget: Int?,
    val used: Int?,
    val holders: List<LoadHolder>,
    val queue: List<QueuedStart>,
    val memory: MachineMemory?,
    val buildSlot: ResourceSlot,
    val updatedAt: Long?,
)
