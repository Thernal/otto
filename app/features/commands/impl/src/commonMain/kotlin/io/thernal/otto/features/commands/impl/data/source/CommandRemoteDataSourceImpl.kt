package io.thernal.otto.features.commands.impl.data.source

import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase
import io.thernal.otto.core.protocol.CommandDto
import io.thernal.otto.core.protocol.CommandResultDto
import io.thernal.otto.core.protocol.ProtocolJson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException

class CommandRemoteDataSourceImpl(
    private val realtimeDatabase: RealtimeDatabase,
) : CommandRemoteDataSource {
    override fun newId(): String {
        return realtimeDatabase.newKey()
    }

    override suspend fun send(
        id: String,
        command: CommandDto,
    ) {
        realtimeDatabase.set(
            path = "commands/${command.macId}/$id",
            value = ProtocolJson.encodeToJsonElement(serializer = CommandDto.serializer(), value = command),
        )
    }

    override suspend fun withdraw(
        macId: String,
        id: String,
    ) {
        realtimeDatabase.remove(path = "commands/$macId/$id")
    }

    override fun result(id: String): Flow<CommandResultDto?> {
        return realtimeDatabase.observe(path = "results/$id").map { node ->
            node?.let { result ->
                try {
                    ProtocolJson.decodeFromJsonElement(deserializer = CommandResultDto.serializer(), element = result)
                } catch (
                    // A result of a newer protocol: read as none, so the command ends unanswered.
                    @Suppress("SwallowedException") unreadable: SerializationException,
                ) {
                    null
                }
            }
        }
    }

    override suspend fun removeResult(id: String) {
        realtimeDatabase.remove(path = "results/$id")
    }
}
