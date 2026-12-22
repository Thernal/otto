package io.thernal.otto.features.asks.impl.data.source

import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase
import io.thernal.otto.core.protocol.AskDto
import io.thernal.otto.core.protocol.ProtocolJson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

class AskRemoteDataSourceImpl(
    private val realtimeDatabase: RealtimeDatabase,
) : AskRemoteDataSource {
    override fun asks(): Flow<Map<String, AskDto>> {
        return realtimeDatabase.observe(path = "asks").map { node ->
            (node as? JsonObject).orEmpty()
                .mapNotNull { (id, ask) -> ask.toAskDto()?.let { dto -> id to dto } }
                .toMap()
        }
    }

    override fun ask(askId: String): Flow<AskDto?> {
        return realtimeDatabase.observe(path = "asks/$askId").map { node -> node?.toAskDto() }
    }

    private fun JsonElement.toAskDto(): AskDto? {
        return try {
            ProtocolJson.decodeFromJsonElement(deserializer = AskDto.serializer(), element = this)
        } catch (
            // An ask of a newer protocol, or a broken one: skipped, not a reason to stop reading the rest.
            @Suppress("SwallowedException") unreadable: SerializationException,
        ) {
            null
        }
    }
}
