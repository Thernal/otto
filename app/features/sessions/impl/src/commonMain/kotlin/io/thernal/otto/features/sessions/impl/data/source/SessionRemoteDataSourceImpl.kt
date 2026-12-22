package io.thernal.otto.features.sessions.impl.data.source

import io.thernal.otto.core.protocol.AgreementDto
import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase
import io.thernal.otto.core.protocol.ArchiveDto
import io.thernal.otto.core.protocol.EventDto
import io.thernal.otto.core.protocol.LimitsDto
import io.thernal.otto.core.protocol.LiveSessionDto
import io.thernal.otto.core.protocol.LoadDto
import io.thernal.otto.core.protocol.MacDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.core.protocol.ResourcesDto
import io.thernal.otto.core.protocol.ScreenDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

class SessionRemoteDataSourceImpl(
    private val realtimeDatabase: RealtimeDatabase,
) : SessionRemoteDataSource {
    override fun sessions(): Flow<Map<String, Map<String, LiveSessionDto>>> {
        return realtimeDatabase.observe(path = "live").map { node ->
            node.children().mapValues { (_, sessions) -> sessions.children(LiveSessionDto.serializer()) }
        }
    }

    override fun archive(): Flow<Map<String, Map<String, ArchiveDto>>> {
        return realtimeDatabase.observe(path = "archive").map { node ->
            node.children().mapValues { (_, sessions) -> sessions.children(ArchiveDto.serializer()) }
        }
    }

    override fun macs(): Flow<Map<String, MacDto>> {
        return realtimeDatabase.observe(path = "macs").map { node -> node.children(MacDto.serializer()) }
    }

    override fun limits(): Flow<Map<String, LimitsDto>> {
        return realtimeDatabase.observe(path = "limits").map { node -> node.children(LimitsDto.serializer()) }
    }

    override fun loads(): Flow<Map<String, LoadDto>> {
        return realtimeDatabase.observe(path = "load").map { node -> node.children(LoadDto.serializer()) }
    }

    override fun agreements(): Flow<Map<String, AgreementDto>> {
        return realtimeDatabase.observe(path = "agreements").map { node -> node.children(AgreementDto.serializer()) }
    }

    override fun events(): Flow<Map<String, EventDto>> {
        return realtimeDatabase.observe(path = "events").map { node -> node.children(EventDto.serializer()) }
    }

    override fun screen(
        macId: String,
        sessionId: String,
    ): Flow<ScreenDto?> {
        return realtimeDatabase.observe(path = "screens/$macId/$sessionId").map { node ->
            (node as? JsonObject)?.let { screen -> mapOf(sessionId to screen) }
                ?.let { screens -> JsonObject(screens).children(ScreenDto.serializer())[sessionId] }
        }
    }

    override fun resources(): Flow<Map<String, ResourcesDto>> {
        return realtimeDatabase.observe(path = "resources").map { node -> node.children(ResourcesDto.serializer()) }
    }

    private fun JsonElement?.children(): Map<String, JsonElement> {
        return (this as? JsonObject).orEmpty()
    }

    private fun <T> JsonElement?.children(serializer: KSerializer<T>): Map<String, T> {
        return children()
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
