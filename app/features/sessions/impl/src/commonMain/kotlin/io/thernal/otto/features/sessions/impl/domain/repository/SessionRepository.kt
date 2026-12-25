package io.thernal.otto.features.sessions.impl.domain.repository

import io.thernal.otto.features.sessions.api.domain.model.AgentHub
import io.thernal.otto.features.sessions.api.domain.model.AgentScreen
import io.thernal.otto.features.sessions.api.domain.model.ArchivedAgent
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import io.thernal.otto.features.sessions.impl.domain.model.AgentFolders
import io.thernal.otto.features.sessions.impl.domain.model.AgentStart
import io.thernal.otto.features.sessions.impl.domain.model.Agreement
import io.thernal.otto.features.sessions.impl.domain.model.HistoryPage
import io.thernal.otto.features.sessions.impl.domain.model.SaidMessage
import io.thernal.otto.features.sessions.impl.domain.model.ScreenPast
import io.thernal.otto.features.sessions.impl.domain.model.StartedAgent
import kotlinx.coroutines.flow.Flow

interface SessionRepository : SessionSharedRepository {
    /** The session's pane as its Mac writes it while someone watches; `null` until it does. */
    fun screen(
        macId: String,
        sessionId: String,
    ): Flow<AgentScreen?>

    /**
     * The last [lines] lines the program of a watched session wrote; `null` when it gives none. Throws when its computer
     * does not answer.
     */
    suspend fun screenPast(
        macId: String,
        sessionId: String,
        lines: Int,
    ): ScreenPast?

    /**
     * All that the agent said in its session, the oldest first; only what came after the message [after] when that is
     * given. Throws with the computer's reason when it did not tell.
     */
    suspend fun said(
        macId: String,
        sessionId: String,
        after: String?,
    ): List<SaidMessage>

    /** Every computer's closed agents, the last closed first. */
    fun archive(): Flow<List<ArchivedAgent>>

    /** That computer's closed agents holding every word of [query], the last closed first. */
    suspend fun searchArchive(
        macId: String,
        query: String,
    ): List<ArchivedAgent>

    /** A page of a closed agent's chat, as [history]. */
    suspend fun archivedHistory(
        macId: String,
        sessionId: String,
        before: String?,
    ): HistoryPage

    /** What the managers agreed: where phone tests and heavy builds run. */
    fun agreements(): Flow<List<Agreement>>

    /**
     * Agrees that [topic] runs [on] a computer's id, or `own`; empty takes it back. Sent to computer [macId], whose
     * daemon writes it. Throws with the computer's reason when it did not.
     */
    suspend fun agree(
        macId: String,
        topic: String,
        on: String,
    )

    /** The repos of the vault's hubs on that computer. */
    suspend fun hubs(macId: String): List<AgentHub>

    /** The folders in the one at [path] of that computer; its home folder's when `null`. */
    suspend fun folders(
        macId: String,
        path: String?,
    ): AgentFolders

    /** Opens an agent on that computer. Throws with the computer's reason when it did not. */
    suspend fun startAgent(
        macId: String,
        start: AgentStart,
    ): StartedAgent

    /**
     * Moves the agent's work to [account] of its computer, where a new chat goes on from a handover: the id of the
     * session that goes on. Takes minutes; throws with the computer's reason when nothing moved.
     */
    suspend fun moveAgent(
        macId: String,
        sessionId: String,
        account: String,
    ): String

    /**
     * The messages before [before], else the newest, read from the session's transcript on its Mac; what is read is
     * kept on this phone ([keptHistory]).
     */
    suspend fun history(
        macId: String,
        sessionId: String,
        before: String?,
    ): HistoryPage

    /**
     * The session's messages this phone has read and kept, the newest last, [HistoryPage.before] where the older ones
     * go on at its Mac; `null` when none are. The chat has them while the computer is off.
     */
    suspend fun keptHistory(
        macId: String,
        sessionId: String,
    ): HistoryPage?

    /** The newest read as the chat reads it, so it is kept. */
    override suspend fun keepHistory(
        macId: String,
        sessionId: String,
    ) {
        history(macId = macId, sessionId = sessionId, before = null)
    }
}
