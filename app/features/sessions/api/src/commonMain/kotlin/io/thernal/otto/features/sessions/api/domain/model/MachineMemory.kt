package io.thernal.otto.features.sessions.api.domain.model

/** A computer's memory. */
data class MachineMemory(
    val usedGb: Double,
    val totalGb: Double,
    val freePct: Int,
    val pressure: MemoryPressure?,
    val swapGb: Double,
)
