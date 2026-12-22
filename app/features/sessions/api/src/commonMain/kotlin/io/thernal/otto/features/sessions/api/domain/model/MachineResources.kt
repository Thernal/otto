package io.thernal.otto.features.sessions.api.domain.model

/** What a Mac lends to the sessions on it: its two devices and its build slot, as its daemon last wrote them. */
data class MachineResources(
    val macId: String,
    val android: ResourceSlot,
    val ios: ResourceSlot,
    val build: ResourceSlot,
    val updatedAt: Long,
)
