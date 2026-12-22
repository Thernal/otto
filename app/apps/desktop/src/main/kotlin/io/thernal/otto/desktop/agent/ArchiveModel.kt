package io.thernal.otto.desktop.agent

import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.core.designsystem.foundation.format.clock
import io.thernal.otto.core.protocol.ArchiveHitDto
import io.thernal.otto.core.protocol.ArchiveSearchDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.desktop.desk.DeskArchive
import io.thernal.otto.desktop.desk.DeskClosed
import io.thernal.otto.desktop.desk.DeskComputer
import io.thernal.otto.desktop.desk.toDeskClosed
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json

/**
 * The archive: the closed chats the board lists, what each online computer finds in its own (`archiveSearch`), and the
 * one that is open, read page by page (`archiveOpen`).
 */
class ArchiveModel(
    private val command: suspend (name: String, args: Map<String, String>) -> CommandResult,
    private val rest: Duration = SEARCH_REST,
    private val timeZone: () -> TimeZone = TimeZone::currentSystemDefault,
) {
    private val mutable = MutableStateFlow(DeskArchive())
    private val json = Json { ignoreUnknownKeys = true }

    /** The current state. */
    val state: StateFlow<DeskArchive> = mutable.asStateFlow()

    /** The closed chats and the computers as they are now. */
    fun update(closed: List<DeskClosed>, computers: List<DeskComputer>) {
        mutable.update { it.copy(listed = closed, computers = computers) }
    }

    /** The search's words as typed; none shows the list again. [search] asks for them. */
    fun query(text: String) {
        mutable.update {
            val words = text.trim()
            when {
                words == it.query.trim() -> it.copy(query = text)
                words.isEmpty() -> it.copy(
                    query = text,
                    results = null,
                    marks = emptyList(),
                    isSearching = false,
                    unsearched = "",
                    hasFailed = false,
                )
                else -> it.copy(query = text, isSearching = true, hasFailed = false)
            }
        }
    }

    fun retry() {
        mutable.update { it.copy(attempt = it.attempt + 1, isSearching = true, hasFailed = false) }
    }

    /**
     * Searches for the words typed, once the typing rests: called again for each change of them, the call before
     * cancelled. An answer to words that changed meanwhile changes nothing.
     */
    suspend fun search() {
        val words = state.value.query.trim()
        if (words.isEmpty() || !state.value.isSearching) {
            return
        }
        delay(rest)
        val (online, offline) = state.value.computers.partition { it.isOnline }
        val answers = coroutineScope {
            online.map { computer ->
                async { computer to command("archiveSearch", mapOf("macId" to computer.id, "q" to words)) }
            }.awaitAll()
        }
        val read = answers.map { (computer, result) ->
            computer to (result as? CommandResult.Done)?.let { found(computer.id, it.message) }
        }
        val results = read.mapNotNull { it.second }
        val unreached = offline + read.filter { it.second == null }.map { it.first }
        mutable.update {
            if (it.query.trim() != words) {
                it
            } else {
                it.copy(
                    results = results.flatten(),
                    marks = words.split(SPACES),
                    isSearching = false,
                    unsearched = unreached.joinToString { computer -> computer.name },
                    hasFailed = results.isEmpty(),
                )
            }
        }
    }

    /** Opens [closed] beside the rows and reads its newest messages. */
    suspend fun open(closed: DeskClosed) {
        mutable.update {
            it.copy(
                selected = closed,
                lines = emptyList(),
                before = null,
                isLoaded = false,
                isLoading = true,
                problem = null,
            )
        }
        read(closed, before = null)
    }

    /** Reads the page older than the oldest shown; after a failure to open, the chat again. */
    suspend fun loadEarlier() {
        val current = state.value
        val closed = current.selected ?: return
        if (current.isLoading || current.isLoaded && current.before == null) {
            return
        }
        mutable.update { it.copy(isLoading = true, problem = null) }
        read(closed, before = current.before)
    }

    private suspend fun read(closed: DeskClosed, before: String?) {
        val args = buildMap {
            put("macId", closed.macId)
            put("sessionId", closed.sessionId)
            before?.let { put("before", it) }
        }
        val result = command("archiveOpen", args)
        val page = (result as? CommandResult.Done)?.let {
            runCatching { json.decodeFromString(AgentHistoryDto.serializer(), it.message) }.getOrNull()
        }
        // A reply for a chat that is no longer open changes nothing.
        mutable.update {
            if (it.selected?.key != closed.key) {
                return@update it
            }
            if (page == null) {
                val reason = (result as? CommandResult.Failed)?.reason?.ifBlank { null } ?: "no transcript came"
                return@update it.copy(isLoading = false, problem = reason)
            }
            val read = page.messages.toAgentLines(emptySet()) { at -> clock(at, timeZone()) }
            val known = read.map { line -> line.id }.toSet()
            it.copy(
                lines = if (before == null) read else read + it.lines.filterNot { line -> line.id in known },
                before = page.before,
                isLoaded = true,
                isLoading = false,
            )
        }
    }

    /** A computer's results; `null` when they do not read. */
    private fun found(macId: String, output: String): List<DeskClosed>? = runCatching {
        ProtocolJson.decodeFromString(ArchiveSearchDto.serializer(), output).results
            .map { hit: ArchiveHitDto -> hit.toDeskClosed(macId) }
    }.getOrNull()
}

private val SEARCH_REST = 400.milliseconds
private val SPACES = Regex("\\s+")
