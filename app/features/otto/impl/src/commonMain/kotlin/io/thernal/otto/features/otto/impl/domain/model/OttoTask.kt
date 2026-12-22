package io.thernal.otto.features.otto.impl.domain.model

/**
 * A task Otto runs; [waitingOn]: what Otto needs from the owner; [profile]: the owner's profile it belongs to — a tag, every profile shows every task;
 * [hue]: its place in the palette that tells tasks apart.
 */
data class OttoTask(
    val id: String,
    val title: String,
    val project: String?,
    val state: OttoTaskState,
    val summary: String?,
    val waitingOn: String?,
    val workers: List<OttoWorker>,
    val workbench: String?,
    val profile: OttoProfile,
    val createdAt: Long,
    val updatedAt: Long,
    val hue: Int = 0,
)
