package io.thernal.otto.features.sessions.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext
import io.thernal.otto.features.sessions.impl.data.model.HistoryDto

/**
 * The messages of each session this phone has read, kept on it: the conversation is in no database, so a chat shows
 * them while its computer is off.
 */
interface HistoryLocalDataSource {
    /** What is kept of the session, the newest last; `null` when nothing is. */
    suspend fun read(
        macId: String,
        sessionId: String,
    ): HistoryDto?

    /** Keeps [history] as all there is of the session; the sessions read longest ago go past a number of them. */
    suspend fun write(
        macId: String,
        sessionId: String,
        history: HistoryDto,
    )
}

/** The kept histories in the app's own files, under a folder of their own. */
expect fun historyLocalDataSource(platformContext: PlatformContext): HistoryLocalDataSource
