package io.thernal.otto.features.sessions.api.domain.model

/**
 * What a computer's agents hold of its budget, Otto's starts held back (first to start first), its memory, disk and
 * build slot, and how busy its processors are ([cpuPct], 0–100).
 */
data class MachineLoad(
    val macId: String,
    val budget: Int?,
    val used: Int?,
    val holders: List<LoadHolder>,
    val queue: List<QueuedStart>,
    val memory: MachineMemory?,
    val buildSlot: ResourceSlot,
    val updatedAt: Long?,
    val disk: MachineDisk? = null,
    val cpuPct: Int? = null,
)
