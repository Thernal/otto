package io.thernal.otto.features.sessions.api.domain.model

/** One thing to pick at a point; [isPick] marks Otto's, [keys] are what it types into a screen. */
data class AgentChoice(
    val label: String,
    val sub: String?,
    val isPick: Boolean,
    val keys: List<String>,
)
