package io.thernal.otto.features.people.impl.data.source

import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase
import io.thernal.otto.core.presentation.api.store.scope.observe
import io.thernal.otto.core.protocol.PersonDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.core.protocol.RequestDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

class PeopleRemoteDataSourceImpl(
    private val realtimeDatabase: RealtimeDatabase,
) : PeopleRemoteDataSource {
    override fun people(): Flow<Map<String, PersonDto>> {
        return realtimeDatabase.observe(path = "people").map { node -> node.children(PersonDto.serializer()) }
    }

    override fun requests(): Flow<Map<String, RequestDto>> {
        return realtimeDatabase.observe(path = "requests").map { node -> node.children(RequestDto.serializer()) }
    }

    private fun <T> JsonElement?.children(serializer: KSerializer<T>): Map<String, T> {
        return (this as? JsonObject).orEmpty()
            .mapNotNull { (id, child) ->
                try {
                    id to ProtocolJson.decodeFromJsonElement(deserializer = serializer, element = child)
                } catch (
                    // A node of a newer protocol, or a broken one: skipped, not a reason to stop reading the rest.
                    @Suppress("SwallowedException") unreadable: SerializationException,
                ) {
                    null
                }
            }
            .toMap()
    }
}
