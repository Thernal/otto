package io.thernal.otto.features.settings.impl.data.source

import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase
import io.thernal.otto.core.protocol.DeviceDto
import io.thernal.otto.core.protocol.MacDto
import io.thernal.otto.core.protocol.ProtocolJson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class DeviceRemoteDataSourceImpl(
    private val realtimeDatabase: RealtimeDatabase,
) : DeviceRemoteDataSource {
    override fun macs(): Flow<Map<String, MacDto>> {
        return realtimeDatabase.observe(path = "macs").map { node -> node.children(MacDto.serializer()) }
    }

    override fun devices(): Flow<Map<String, DeviceDto>> {
        return realtimeDatabase.observe(path = "devices").map { node -> node.children(DeviceDto.serializer()) }
    }

    override suspend fun renamePhone(
        deviceId: String,
        name: String,
    ) {
        realtimeDatabase.update(
            path = "devices/$deviceId",
            values = mapOf("name" to JsonPrimitive(name), "named" to JsonPrimitive("chosen")),
        )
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
