package io.thernal.otto.features.sessions.api.domain.model

/** One slot: free while [holder] is null; [since] is when the holder took it, [waiting] how many ask for it now. */
data class ResourceSlot(
    val holder: ResourceHolder?,
    val since: Long?,
    val waiting: Int,
)
