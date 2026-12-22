package io.thernal.otto.features.sessions.impl.data.source

import io.thernal.otto.core.protocol.AgreementDto
import io.thernal.otto.core.protocol.ArchiveDto
import io.thernal.otto.core.protocol.EventDto
import io.thernal.otto.core.protocol.LimitsDto
import io.thernal.otto.core.protocol.LiveSessionDto
import io.thernal.otto.core.protocol.LoadDto
import io.thernal.otto.core.protocol.MacDto
import io.thernal.otto.core.protocol.ResourcesDto
import io.thernal.otto.core.protocol.ScreenDto
import kotlinx.coroutines.flow.Flow

/** Each node now and on every change; ends with `DatabaseException` when the rules refuse the read. */
interface SessionRemoteDataSource {
    /** By the Mac's id, then the session's. */
    fun sessions(): Flow<Map<String, Map<String, LiveSessionDto>>>

    fun macs(): Flow<Map<String, MacDto>>

    /** By the account's id. */
    fun limits(): Flow<Map<String, LimitsDto>>

    /** By the computer's id. */
    fun loads(): Flow<Map<String, LoadDto>>

    /** What the managers agreed, by topic (`phoneTests`, `heavyBuilds`). */
    fun agreements(): Flow<Map<String, AgreementDto>>

    /** By the computer's id: its latest. */
    fun events(): Flow<Map<String, EventDto>>

    /** A session's pane as text; `null` while nobody has it written. */
    fun screen(
        macId: String,
        sessionId: String,
    ): Flow<ScreenDto?>

    /** By the Mac's id. */
    fun resources(): Flow<Map<String, ResourcesDto>>

    /** Each computer's closed agents, by computer and session id. */
    fun archive(): Flow<Map<String, Map<String, ArchiveDto>>>
}
