package io.thernal.otto.features.sessions.impl.data.repository

import io.thernal.otto.core.storage.api.data.KeyValueStore
import io.thernal.otto.core.storage.api.data.stringKey
import io.thernal.otto.features.sessions.api.domain.repository.FinishedSeenRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** A line per agent: its key, a tab, the end of the turn looked at. A key holds no tab. */
class FinishedSeenRepositoryImpl(
    private val keyValueStore: KeyValueStore,
) : FinishedSeenRepository {
    override fun seen(): Flow<Map<String, Long>> {
        return keyValueStore.observe(Seen).map { stored -> stored.toSeen() }
    }

    override suspend fun see(
        key: String,
        at: Long,
        live: Set<String>,
    ) {
        val seen = seen().first()
        if (seen[key] ?: 0L >= at) {
            return
        }
        val next = seen.filterKeys { agent -> agent in live } + (key to at)
        val lines = next.map { (agent, time) -> "$agent$SEPARATOR_TIME$time" }
        keyValueStore.set(key = Seen, value = lines.joinToString(separator = SEPARATOR_LINE))
    }

    private fun String?.toSeen(): Map<String, Long> {
        return this?.split(SEPARATOR_LINE)
            ?.mapNotNull { line ->
                val at = line.indexOf(SEPARATOR_TIME)
                val time = if (at <= 0) {
                    null
                } else {
                    line.substring(startIndex = at + 1).toLongOrNull()
                }
                time?.let { line.substring(startIndex = 0, endIndex = at) to it }
            }
            ?.toMap()
            .orEmpty()
    }
}

private val Seen = stringKey("sessions_finished_seen")
private const val SEPARATOR_LINE = "\n"
private const val SEPARATOR_TIME = '\t'
