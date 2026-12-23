package io.thernal.otto.features.home.impl.domain.repository

import kotlinx.coroutines.flow.Flow

/** The names the owner gives. An agent's and a computer's are theirs everywhere; a project's is this phone's alone. */
interface NameRepository {
    /** The projects' own names by [projectKey]. */
    fun projects(): Flow<Map<String, String>>

    /** A blank [name] gives the project its folder's back. */
    suspend fun nameProject(
        key: String,
        name: String,
    )

    /** A blank [name] gives the agent its own title back. Throws when its computer did not take it. */
    suspend fun nameAgent(
        macId: String,
        sessionId: String,
        name: String,
    )

    /** Throws when the computer did not take it. */
    suspend fun nameComputer(
        macId: String,
        name: String,
    )
}

/** The key of the project [id] on the computer [macId]. */
internal fun projectKey(
    macId: String,
    id: String,
): String {
    return "$macId|$id"
}
