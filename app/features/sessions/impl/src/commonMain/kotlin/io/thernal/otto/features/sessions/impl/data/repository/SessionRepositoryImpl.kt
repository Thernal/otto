package io.thernal.otto.features.sessions.impl.data.repository

import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.firebase.database.api.data.DatabaseException
import io.thernal.otto.core.protocol.AgentMoveOutputDto
import io.thernal.otto.core.protocol.AgentStartOutputDto
import io.thernal.otto.core.protocol.ArchiveSearchDto
import io.thernal.otto.core.protocol.FoldersListDto
import io.thernal.otto.core.protocol.HubsListDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.core.protocol.RepliesDto
import io.thernal.otto.core.protocol.ScreenPastDto
import io.thernal.otto.core.protocol.reply.replyLines
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.sessions.api.domain.model.Account
import io.thernal.otto.features.sessions.api.domain.model.AccountLimits
import io.thernal.otto.features.sessions.api.domain.model.AgentHub
import io.thernal.otto.features.sessions.api.domain.model.AgentScreen
import io.thernal.otto.features.sessions.api.domain.model.ArchivedAgent
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.api.domain.model.MachineEvent
import io.thernal.otto.features.sessions.api.domain.model.MachineLoad
import io.thernal.otto.features.sessions.api.domain.model.MachineResources
import io.thernal.otto.features.sessions.impl.data.mapper.toAccountLimits
import io.thernal.otto.features.sessions.impl.data.mapper.toAgentFolders
import io.thernal.otto.features.sessions.impl.data.mapper.toAgentHub
import io.thernal.otto.features.sessions.impl.data.mapper.toAgentScreen
import io.thernal.otto.features.sessions.impl.data.mapper.toArchivedAgent
import io.thernal.otto.features.sessions.impl.data.mapper.toArgs
import io.thernal.otto.features.sessions.impl.data.mapper.toHistoryPage
import io.thernal.otto.features.sessions.impl.data.mapper.toLiveSession
import io.thernal.otto.features.sessions.impl.data.mapper.toMac
import io.thernal.otto.features.sessions.impl.data.mapper.toMachineEvent
import io.thernal.otto.features.sessions.impl.data.mapper.toMachineLoad
import io.thernal.otto.features.sessions.impl.data.mapper.toMachineResources
import io.thernal.otto.features.sessions.impl.data.mapper.toOutput
import io.thernal.otto.features.sessions.impl.data.mapper.toStartedAgent
import io.thernal.otto.features.sessions.impl.data.model.HistoryDto
import io.thernal.otto.features.sessions.impl.data.source.HistoryLocalDataSource
import io.thernal.otto.features.sessions.impl.data.source.SessionRemoteDataSource
import io.thernal.otto.features.sessions.impl.domain.model.AgentFolders
import io.thernal.otto.features.sessions.impl.domain.model.AgentStart
import io.thernal.otto.features.sessions.impl.domain.model.Agreement
import io.thernal.otto.features.sessions.impl.domain.model.HistoryPage
import io.thernal.otto.features.sessions.impl.domain.model.SaidMessage
import io.thernal.otto.features.sessions.impl.domain.model.ScreenPast
import io.thernal.otto.features.sessions.impl.domain.model.StartedAgent
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException

@Suppress("TooManyFunctions") // The repository's own functions, each one of its interface.
class SessionRepositoryImpl(
    private val sessionRemoteDataSource: SessionRemoteDataSource,
    private val commandSharedRepository: CommandSharedRepository,
    private val historyLocalDataSource: HistoryLocalDataSource,
    private val reader: CoroutineDispatcher = Dispatchers.Default,
) : SessionRepository {
    /** One page kept at a time: each is laid over what the one before it left. */
    private val keeping = Mutex()

    override fun sessions(): Flow<List<LiveSession>> {
        return sessionRemoteDataSource.sessions()
            .map { macs ->
                macs.flatMap { (macId, sessions) ->
                    sessions.map { (id, session) -> session.toLiveSession(macId = macId, id = id) }
                }
                    .sortedByDescending { session -> session.updatedAt }
            }
            .whileReadable()
    }

    override fun macs(): Flow<List<Mac>> {
        return sessionRemoteDataSource.macs()
            .map { macs -> macs.map { (id, mac) -> mac.toMac(id = id) }.sortedBy { mac -> mac.name } }
            .whileReadable()
    }

    override fun accounts(): Flow<List<Account>> {
        return macs().map { macs ->
            macs.flatMap { mac -> mac.aliases.entries }
                .sortedBy { (alias, _) -> alias }
                .distinctBy { (_, accountId) -> accountId }
                .mapIndexed { index, (alias, accountId) -> Account(id = accountId, alias = alias, place = index + 1) }
        }
    }

    override fun limits(): Flow<List<AccountLimits>> {
        return sessionRemoteDataSource.limits()
            .map { limits -> limits.map { (accountId, limit) -> limit.toAccountLimits(accountId = accountId) } }
            .whileReadable()
    }

    override fun loads(): Flow<List<MachineLoad>> {
        return sessionRemoteDataSource.loads()
            .map { loads ->
                loads.map { (macId, node) -> node.toMachineLoad(macId = macId) }
                    .sortedBy { load -> load.macId }
            }
            .whileReadable()
    }

    override fun events(): Flow<List<MachineEvent>> {
        return sessionRemoteDataSource.events()
            .map { events -> events.mapNotNull { (macId, node) -> node.toMachineEvent(macId = macId) } }
            .whileReadable()
    }

    override fun resources(): Flow<List<MachineResources>> {
        return sessionRemoteDataSource.resources()
            .map { resources ->
                resources.map { (macId, node) -> node.toMachineResources(macId = macId) }
                    .sortedBy { machine -> machine.macId }
            }
            .whileReadable()
    }

    override fun screen(
        macId: String,
        sessionId: String,
    ): Flow<AgentScreen?> {
        return sessionRemoteDataSource.screen(macId = macId, sessionId = sessionId)
            .map { screen -> screen?.toAgentScreen(macId = macId, sessionId = sessionId) }
            // Refused too: rules deployed after the chat opened let the screen through without opening it again.
            .retryWhen { _, _ ->
                emit(null)
                delay(RetryDelay)
                true
            }
    }

    override suspend fun history(
        macId: String,
        sessionId: String,
        before: String?,
    ): HistoryPage {
        // The newest: only what came after the last message kept, when one is.
        val after = if (before == null) {
            historyLocalDataSource.read(macId = macId, sessionId = sessionId)?.messages?.lastOrNull()?.id
        } else {
            null
        }
        val page = page(
            macId = macId,
            name = CommandName.History,
            sessionId = sessionId,
            before = before,
            after = after,
        )
        val history = keeping.withLock {
            val kept = historyLocalDataSource.read(macId = macId, sessionId = sessionId)
            val history = kept.with(page = page, before = before)
            if (history != kept) {
                historyLocalDataSource.write(macId = macId, sessionId = sessionId, history = history)
            }
            history
        }
        // What followed the kept messages comes with them: the chat lays it over what it shows from their first on.
        return if (page.after == null) {
            page.toHistoryPage()
        } else {
            history.toHistoryPage()
        }
    }

    override suspend fun keptHistory(
        macId: String,
        sessionId: String,
    ): HistoryPage? {
        return historyLocalDataSource.read(macId = macId, sessionId = sessionId)?.toHistoryPage()
    }

    override fun archive(): Flow<List<ArchivedAgent>> {
        return sessionRemoteDataSource.archive()
            .map { computers ->
                computers
                    .flatMap { (macId, closed) ->
                        closed.map { (sessionId, agent) ->
                            agent.toArchivedAgent(macId = macId, sessionId = sessionId)
                        }
                    }
                    .sortedByDescending { agent -> agent.closedAt }
            }
            .whileReadable()
    }

    override suspend fun searchArchive(
        macId: String,
        query: String,
    ): List<ArchivedAgent> {
        val output = commandSharedRepository
            .run(macId = macId, name = CommandName.ArchiveSearch, args = mapOf(QUERY to query))
            .toOutput()
        return try {
            ProtocolJson.decodeFromString(deserializer = ArchiveSearchDto.serializer(), string = output)
                .results
                .map { hit -> hit.toArchivedAgent(macId = macId) }
        } catch (unreadable: SerializationException) {
            throw Failure(message = "The computer's search results are unreadable", cause = unreadable)
        }
    }

    override suspend fun screenPast(
        macId: String,
        sessionId: String,
        lines: Int,
    ): ScreenPast? {
        val outcome = commandSharedRepository.run(
            macId = macId,
            name = CommandName.ScreenPast,
            args = mapOf(SESSION_ID to sessionId, LINES to lines.toString()),
        )
        // Its computer said no: the program gives none, or its Otto does not know the command yet.
        if (outcome is CommandOutcome.Failed) {
            return null
        }
        return try {
            val past = ProtocolJson.decodeFromString(
                deserializer = ScreenPastDto.serializer(),
                string = outcome.toOutput(),
            )
            ScreenPast(text = past.text, cols = past.cols)
        } catch (unreadable: SerializationException) {
            throw Failure(message = "The computer's screen is unreadable", cause = unreadable)
        }
    }

    override suspend fun said(
        macId: String,
        sessionId: String,
        after: String?,
    ): List<SaidMessage> {
        val output = commandSharedRepository.run(
            macId = macId,
            name = CommandName.Replies,
            args = mapOf(SESSION_ID to sessionId) + listOfNotNull(after?.let { AFTER to it }),
        )
            .toOutput()
        // A long session has thousands of lines.
        return withContext(reader) {
            try {
                ProtocolJson.decodeFromString(deserializer = RepliesDto.serializer(), string = output)
                    .messages
                    .map { message -> SaidMessage(id = message.id, lines = replyLines(message.text)) }
            } catch (unreadable: SerializationException) {
                throw Failure(message = "What it said is unreadable", cause = unreadable)
            }
        }
    }

    override suspend fun archivedHistory(
        macId: String,
        sessionId: String,
        before: String?,
    ): HistoryPage {
        val page = page(macId = macId, name = CommandName.ArchiveOpen, sessionId = sessionId, before = before)
        return page.toHistoryPage()
    }

    /** A page of a chat's messages: a live session's `history`, or a closed one's `archiveOpen`. */
    private suspend fun page(
        macId: String,
        name: CommandName,
        sessionId: String,
        before: String?,
        after: String? = null,
    ): HistoryDto {
        val args = buildMap {
            put(SESSION_ID, sessionId)
            before?.let { put(BEFORE, it) }
            after?.let { put(AFTER, it) }
        }
        val output = commandSharedRepository.run(macId = macId, name = name, args = args).toOutput()
        return try {
            ProtocolJson.decodeFromString(deserializer = HistoryDto.serializer(), string = output)
        } catch (unreadable: SerializationException) {
            throw Failure(message = "The computer's history is unreadable", cause = unreadable)
        }
    }

    override fun agreements(): Flow<List<Agreement>> {
        return sessionRemoteDataSource.agreements()
            .map { agreed -> agreed.map { (topic, agreement) -> Agreement(topic = topic, on = agreement.on) } }
            .whileReadable()
    }

    override suspend fun agree(
        macId: String,
        topic: String,
        on: String,
    ) {
        commandSharedRepository.run(
            macId = macId,
            name = CommandName.AgreementSet,
            args = mapOf(TOPIC to topic, ON to on),
        ).toOutput()
    }

    override suspend fun hubs(macId: String): List<AgentHub> {
        val output = commandSharedRepository.run(macId = macId, name = CommandName.HubsList, args = emptyMap())
            .toOutput()
        return try {
            ProtocolJson.decodeFromString(deserializer = HubsListDto.serializer(), string = output)
                .repos
                .map { repo -> repo.toAgentHub() }
        } catch (unreadable: SerializationException) {
            throw Failure(message = "The computer's list of repos is unreadable", cause = unreadable)
        }
    }

    override suspend fun folders(
        macId: String,
        path: String?,
    ): AgentFolders {
        val args = path?.let { folder -> mapOf("path" to folder) }.orEmpty()
        val output = commandSharedRepository.run(macId = macId, name = CommandName.FoldersList, args = args).toOutput()
        return try {
            ProtocolJson.decodeFromString(deserializer = FoldersListDto.serializer(), string = output).toAgentFolders()
        } catch (unreadable: SerializationException) {
            throw Failure(message = "The computer's list of folders is unreadable", cause = unreadable)
        }
    }

    override suspend fun startAgent(
        macId: String,
        start: AgentStart,
    ): StartedAgent {
        val output = commandSharedRepository.run(macId = macId, name = CommandName.AgentStart, args = start.toArgs())
            .toOutput()
        return try {
            ProtocolJson.decodeFromString(deserializer = AgentStartOutputDto.serializer(), string = output)
                .toStartedAgent()
        } catch (unreadable: SerializationException) {
            throw Failure(message = "The computer's answer is unreadable", cause = unreadable)
        }
    }

    override suspend fun moveAgent(
        macId: String,
        sessionId: String,
        account: String,
    ): String {
        val output = commandSharedRepository.run(
            macId = macId,
            name = CommandName.SwitchAlias,
            args = mapOf("sessionId" to sessionId, "alias" to account),
        ).toOutput()
        return try {
            ProtocolJson.decodeFromString(deserializer = AgentMoveOutputDto.serializer(), string = output).sessionId
        } catch (unreadable: SerializationException) {
            // An Otto older than this one answers in words.
            throw Failure(message = "The computer's answer is unreadable", cause = unreadable)
        }
    }

    /** Retried while the database is out of reach; refused — the phone no longer the owner's — it reads as empty. */
    private fun <T> Flow<List<T>>.whileReadable(): Flow<List<T>> {
        return retryWhen { error, _ ->
            val isRetried = error !is DatabaseException || !error.isPermissionDenied
            if (isRetried) {
                delay(RetryDelay)
            }
            isRetried
        }
            .catch { emit(emptyList()) }
    }
}

/**
 * What is kept of a session once [page] — the newest when [before] is `null`, else the one older than [before] — is
 * laid over it: the newest page takes the place of the kept messages from its first one on, or of all of them when it
 * does not reach back to them; an older page goes before them when it is the one they stop at; what came after a kept
 * message goes after it. At most [MAX_KEPT]
 * messages, the newest, and `before` the first of them when older ones are left.
 */
private fun HistoryDto?.with(
    page: HistoryDto,
    before: String?,
): HistoryDto {
    val kept = this ?: return page.trimmed()
    val merged = when {
        page.after != null -> {
            val at = kept.messages.indexOfFirst { message -> message.id == page.after }
            if (at < 0) {
                kept
            } else {
                HistoryDto(messages = kept.messages.take(at + 1) + page.messages, before = kept.before)
            }
        }

        before == null -> {
            val from = kept.messages.indexOfFirst { message -> message.id == page.messages.firstOrNull()?.id }
            if (from < 0) {
                page
            } else {
                HistoryDto(messages = kept.messages.take(from) + page.messages, before = kept.before)
            }
        }

        before == kept.before -> HistoryDto(messages = page.messages + kept.messages, before = page.before)

        else -> kept
    }
    return merged.trimmed()
}

private fun HistoryDto.trimmed(): HistoryDto {
    if (messages.size <= MAX_KEPT) {
        return this
    }
    val newest = messages.takeLast(MAX_KEPT)
    return HistoryDto(messages = newest, before = newest.first().id)
}

private val RetryDelay = 30.seconds

private const val SESSION_ID = "sessionId"
private const val LINES = "lines"
private const val BEFORE = "before"
private const val AFTER = "after"
private const val QUERY = "q"
private const val TOPIC = "topic"
private const val ON = "on"

/** The most messages kept of one session on the phone. */
private const val MAX_KEPT = 2_000
