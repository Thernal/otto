package io.thernal.otto.features.sessions.impl.data.source

import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase
import io.thernal.otto.core.protocol.AudioDto
import io.thernal.otto.core.protocol.ProtocolJson

class AudioRemoteDataSourceImpl(
    private val realtimeDatabase: RealtimeDatabase,
) : AudioRemoteDataSource {
    override fun newId(): String {
        return realtimeDatabase.newKey()
    }

    override suspend fun send(
        macId: String,
        id: String,
        audio: AudioDto,
    ) {
        realtimeDatabase.set(
            path = "audio/$macId/$id",
            value = ProtocolJson.encodeToJsonElement(serializer = AudioDto.serializer(), value = audio),
        )
    }

    override suspend fun withdraw(
        macId: String,
        id: String,
    ) {
        realtimeDatabase.remove(path = "audio/$macId/$id")
    }
}
