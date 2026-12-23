package io.thernal.otto.features.home.impl

import io.thernal.otto.features.home.impl.domain.repository.NameRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeNameRepository : NameRepository {
    val projects = MutableStateFlow<Map<String, String>>(emptyMap())

    /** What was named, and how: `mac|session` of an agent, `mac` of a computer. */
    val named = mutableListOf<Pair<String, String>>()

    override fun projects(): Flow<Map<String, String>> = projects

    override suspend fun nameProject(
        key: String,
        name: String,
    ) {
        projects.value += key to name
    }

    override suspend fun nameAgent(
        macId: String,
        sessionId: String,
        name: String,
    ) {
        named += "$macId|$sessionId" to name
    }

    override suspend fun nameComputer(
        macId: String,
        name: String,
    ) {
        named += macId to name
    }
}
