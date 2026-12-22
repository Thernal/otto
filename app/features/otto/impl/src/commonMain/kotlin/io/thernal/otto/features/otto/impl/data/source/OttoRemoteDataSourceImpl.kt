package io.thernal.otto.features.otto.impl.data.source

import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase
import io.thernal.otto.core.firebase.database.api.data.ServerValue
import io.thernal.otto.core.protocol.ActionDto
import io.thernal.otto.core.protocol.AssistantDto
import io.thernal.otto.core.protocol.InboxKind
import io.thernal.otto.core.protocol.InboxMessageDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.core.protocol.FileUploadDto
import io.thernal.otto.core.protocol.TaskDto
import io.thernal.otto.core.protocol.UploadDto
import io.thernal.otto.core.protocol.toAssistants
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

class OttoRemoteDataSourceImpl(
    private val realtimeDatabase: RealtimeDatabase,
) : OttoRemoteDataSource {
    override fun messages(deviceId: String): Flow<Map<String, InboxMessageDto>> {
        return realtimeDatabase.observe(path = "inbox/$deviceId").map { node ->
            (node as? JsonObject).orEmpty()
                .mapNotNull { (id, message) -> message.decodeOrNull(InboxMessageDto.serializer())?.let { id to it } }
                .filter { (_, message) -> message.kind == InboxKind.Otto }
                .toMap()
        }
    }

    override suspend fun remove(
        deviceId: String,
        ids: Set<String>,
    ) {
        // One update of the children, not a remove of the inbox: the rules let the phone delete messages only.
        realtimeDatabase.update(path = "inbox/$deviceId", values = ids.associateWith { JsonNull })
    }

    override fun newUploadId(): String {
        return realtimeDatabase.newKey()
    }

    override suspend fun upload(
        macId: String,
        id: String,
        upload: UploadDto,
    ) {
        realtimeDatabase.set(
            path = "uploads/$macId/$id",
            value = ProtocolJson.encodeToJsonElement(serializer = UploadDto.serializer(), value = upload),
        )
    }

    override suspend fun uploadFileMeta(
        macId: String,
        id: String,
        meta: FileUploadDto,
    ) {
        realtimeDatabase.set(
            path = "uploads/$macId/$id",
            value = ProtocolJson.encodeToJsonElement(serializer = FileUploadDto.serializer(), value = meta),
        )
    }

    override suspend fun uploadFileChunk(
        macId: String,
        id: String,
        key: String,
        data: String,
    ) {
        realtimeDatabase.set(path = "uploads/$macId/$id/chunks/$key", value = JsonPrimitive(data))
    }

    override suspend fun touchUpload(
        macId: String,
        id: String,
    ) {
        realtimeDatabase.set(path = "uploads/$macId/$id/lastChunkAt", value = ServerValue.Timestamp)
    }

    override suspend fun withdrawUpload(
        macId: String,
        id: String,
    ) {
        realtimeDatabase.remove(path = "uploads/$macId/$id")
    }

    override fun assistants(): Flow<List<AssistantDto>> {
        return realtimeDatabase.observe(path = "assistant").map { node -> node.toAssistants() }
    }

    override fun taskMacId(taskId: String): Flow<String?> {
        return realtimeDatabase.observe(path = "tasks/$taskId/macId")
            .map { node -> (node as? JsonPrimitive)?.contentOrNull }
    }

    override fun tasks(): Flow<Map<String, TaskDto>> {
        return realtimeDatabase.observe(path = "tasks").map { node ->
            (node as? JsonObject).orEmpty()
                .mapNotNull { (id, task) -> task.decodeOrNull(TaskDto.serializer())?.let { id to it } }
                .toMap()
        }
    }

    override fun actions(): Flow<Map<String, ActionDto>> {
        return realtimeDatabase.observe(path = "actions").map { node ->
            (node as? JsonObject).orEmpty()
                .mapNotNull { (id, action) -> action.decodeOrNull(ActionDto.serializer())?.let { id to it } }
                .toMap()
        }
    }

    private fun <T> JsonElement.decodeOrNull(deserializer: DeserializationStrategy<T>): T? {
        if (this is JsonNull) {
            return null
        }
        return try {
            ProtocolJson.decodeFromJsonElement(deserializer = deserializer, element = this)
        } catch (
            // A node of a newer protocol, or a broken one: skipped, not a reason to stop reading the rest.
            @Suppress("SwallowedException") unreadable: SerializationException,
        ) {
            null
        }
    }
}
