package io.thernal.otto.features.sessions.impl.presentation.view.archive

import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.observeWhileSubscribed
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.features.sessions.api.domain.model.ArchivedAgent
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.presentation.view.archive.contract.ArchiveIntent
import io.thernal.otto.features.sessions.impl.presentation.view.archive.contract.ArchiveState
import io.thernal.otto.features.sessions.impl.presentation.view.archive.mapper.toArchiveDays
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.datetime.TimeZone

/**
 * The archive: every computer's closed chats from the database, or — while the field has words — what each online
 * computer finds in its own archive (`archiveSearch`), asked once the typing rests. A newer search drops the older.
 */
internal class ArchiveLogic(
    private val sessionRepository: SessionRepository,
    private val clock: Clock = Clock.System,
    private val timeZone: () -> TimeZone = TimeZone::currentSystemDefault,
) : Logic<ArchiveState, ArchiveIntent, Nothing> {
    private typealias Scope = StoreScope<ArchiveState, Nothing>

    private var closed: List<ArchivedAgent> = emptyList()
    private var macs: List<Mac> = emptyList()
    private var searching: Job? = null

    override fun Scope.onStart() {
        observeWhileSubscribed(combine(sessionRepository.archive(), sessionRepository.macs(), ::Pair)) { (all, known) ->
            closed = all
            macs = known
            setState { copy(count = all.size, isLoaded = true) }
            if (state.query.isBlank()) {
                list()
            }
        }
    }

    override fun Scope.onIntent(intent: ArchiveIntent) {
        when (intent) {
            is ArchiveIntent.Query -> {
                val isSameSearch = intent.text.trim() == state.query.trim()
                setState { copy(query = intent.text) }
                if (!isSameSearch) {
                    search(after = SearchDelay)
                }
            }

            ArchiveIntent.Retry -> search(after = 0.milliseconds)
        }
    }

    private fun Scope.list() {
        val days = closed.toDays()
        setState {
            copy(
                days = days,
                marks = persistentListOf(),
                found = null,
                unsearched = "",
                isSearching = false,
                hasFailed = false,
            )
        }
    }

    private fun Scope.search(after: Duration) {
        searching?.cancel()
        val query = state.query.trim()
        if (query.isEmpty()) {
            list()
            return
        }
        setState { copy(isSearching = true, hasFailed = false) }
        searching = launch {
            delay(after)
            val now = clock.now()
            val (online, offline) = macs.partition { mac -> mac.isOnline(now) }
            val answers = coroutineScope {
                online.map { mac ->
                    async {
                        mac to safeCall { sessionRepository.searchArchive(macId = mac.id, query = query) }
                    }
                }.awaitAll()
            }
            val results = answers.mapNotNull { (_, answer) -> answer.getOrNull() }
            val unreached = offline + answers.filter { (_, answer) -> answer.isFailure }.map { (mac, _) -> mac }
            val found = results.flatten()
            val days = found.toDays()
            setState {
                copy(
                    days = days,
                    marks = query.split(Spaces).toImmutableList(),
                    found = found.size.takeIf { results.isNotEmpty() },
                    unsearched = unreached.joinToString { mac -> mac.name },
                    isSearching = false,
                    hasFailed = results.isEmpty(),
                )
            }
        }
    }

    private fun List<ArchivedAgent>.toDays() = toArchiveDays(
        computers = if (macs.size > 1) {
            macs.associate { mac -> mac.id to mac.name }
        } else {
            emptyMap()
        },
        now = clock.now(),
        timeZone = timeZone(),
    )
}

private val SearchDelay = 400.milliseconds

private val Spaces = Regex("""\s+""")
