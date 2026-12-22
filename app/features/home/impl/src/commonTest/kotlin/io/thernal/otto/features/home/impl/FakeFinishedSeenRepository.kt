package io.thernal.otto.features.home.impl

import io.thernal.otto.features.sessions.api.domain.repository.FinishedSeenRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeFinishedSeenRepository : FinishedSeenRepository {
    val seen = MutableStateFlow<Map<String, Long>>(emptyMap())

    override fun seen(): Flow<Map<String, Long>> = seen

    override suspend fun see(
        key: String,
        at: Long,
        live: Set<String>,
    ) {
        seen.value = seen.value.filterKeys { agent -> agent in live } + (key to at)
    }
}
