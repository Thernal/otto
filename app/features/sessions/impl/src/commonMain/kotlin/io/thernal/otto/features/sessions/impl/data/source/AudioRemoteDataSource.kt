package io.thernal.otto.features.sessions.impl.data.source

import io.thernal.otto.core.protocol.AudioDto

/** `/audio/{macId}/{audioId}`: recordings for the Mac to write down. */
interface AudioRemoteDataSource {
    fun newId(): String

    /** Completes when the server has it; offline it waits for the connection. */
    suspend fun send(
        macId: String,
        id: String,
        audio: AudioDto,
    )

    /** Takes back a recording no Mac read; one already read is gone. */
    suspend fun withdraw(
        macId: String,
        id: String,
    )
}
