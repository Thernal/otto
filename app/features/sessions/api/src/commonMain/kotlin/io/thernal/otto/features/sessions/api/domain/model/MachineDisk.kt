package io.thernal.otto.features.sessions.api.domain.model

/** The disk a computer's files are on. */
data class MachineDisk(
    val usedGb: Double,
    val totalGb: Double,
)
