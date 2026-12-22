package io.thernal.otto.features.sessions.api.domain.repository

import kotlinx.coroutines.flow.Flow

/**
 * The finished turns the owner has looked at, kept on this phone: by agent key (`macId|sessionId`), the end of the last
 * turn whose chat was open. A row is marked finished, in green, until then.
 */
interface FinishedSeenRepository {
    fun seen(): Flow<Map<String, Long>>

    /** The chat of [key] was looked at with its last turn ended [at]; only the agents in [live] are kept. */
    suspend fun see(
        key: String,
        at: Long,
        live: Set<String>,
    )
}
