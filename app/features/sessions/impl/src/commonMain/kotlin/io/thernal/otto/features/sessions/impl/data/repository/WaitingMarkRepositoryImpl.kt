package io.thernal.otto.features.sessions.impl.data.repository

import io.thernal.otto.core.storage.api.data.Key
import io.thernal.otto.core.storage.api.data.KeyValueStore
import io.thernal.otto.core.storage.api.data.stringKey
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.WaitingMark
import io.thernal.otto.features.sessions.api.domain.model.WaitingMarks
import io.thernal.otto.features.sessions.api.domain.repository.WaitingMarkRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A text per mark, a line per agent: its key, a tab, since when it waited. A key holds no tab. */
class WaitingMarkRepositoryImpl(
    private val keyValueStore: KeyValueStore,
) : WaitingMarkRepository {
    private val writing = Mutex()

    override fun marks(): Flow<WaitingMarks> {
        val kept = WaitingMark.entries.map { mark ->
            keyValueStore.observe(mark.stored()).map { text -> mark to text.toMarks() }
        }
        return combine(kept) { marks -> WaitingMarks(marks = marks.toMap()) }
    }

    override suspend fun mark(
        mark: WaitingMark,
        sessions: List<LiveSession>,
        live: List<LiveSession>,
    ) {
        val keys = live.map { session -> session.key }.toSet()
        change(mark) { marks ->
            marks.filterKeys { key -> key in keys } + sessions.map { session -> session.key to session.waitsSince }
        }
    }

    override suspend fun unmark(
        mark: WaitingMark,
        session: LiveSession,
    ) {
        change(mark) { marks -> marks - session.key }
    }

    private suspend fun change(
        mark: WaitingMark,
        next: (Map<String, Long>) -> Map<String, Long>,
    ) {
        writing.withLock {
            val before = keyValueStore.get(mark.stored()).toMarks()
            val after = next(before)
            if (after != before) {
                val lines = after.map { (key, at) -> "$key$SEPARATOR_TIME$at" }
                keyValueStore.set(key = mark.stored(), value = lines.joinToString(separator = SEPARATOR_LINE))
            }
        }
    }

    private fun String?.toMarks(): Map<String, Long> {
        return orEmpty()
            .split(SEPARATOR_LINE)
            .mapNotNull { line ->
                val key = line.substringBefore(delimiter = SEPARATOR_TIME, missingDelimiterValue = "")
                val at = line.substringAfter(delimiter = SEPARATOR_TIME).toLongOrNull()
                if (key.isEmpty() || at == null) {
                    null
                } else {
                    key to at
                }
            }
            .toMap()
    }

    private fun WaitingMark.stored(): Key<String> {
        return when (this) {
            WaitingMark.Done -> Done
            WaitingMark.Read -> Read
            WaitingMark.Later -> Later
        }
    }
}

/** The name it had while opening a chat was what took a finished agent out of Waiting. */
private val Done = stringKey("sessions_finished_seen")
private val Read = stringKey("sessions_waiting_read")
private val Later = stringKey("sessions_waiting_later")
private const val SEPARATOR_LINE = "\n"
private const val SEPARATOR_TIME = '\t'
