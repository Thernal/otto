package io.thernal.otto.features.people.api.domain.model

/**
 * What the agent of [person] asks the computer [macId] for: the [command]'s name, its [words] and the values it was
 * given, as they were sent. [isAlways]: it ran without asking. [sessionId] is the agent that does it, in [path].
 */
data class PersonRequest(
    val id: String,
    val macId: String,
    val mac: String,
    val personId: String,
    val person: String,
    val command: String,
    val words: String,
    val params: Map<String, String>,
    val state: PersonRequestState,
    val isAlways: Boolean,
    val path: String?,
    val sessionId: String?,
    val error: String?,
    val createdAt: Long,
    val updatedAt: Long,
)
