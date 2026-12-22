package io.thernal.otto.features.auth.impl.data.source

import io.thernal.otto.features.auth.impl.data.model.DeviceRefreshRequestDto
import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase
import io.thernal.otto.core.protocol.ProtocolJson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

class DeviceRemoteDataSourceImpl(
    private val realtimeDatabase: RealtimeDatabase,
) : DeviceRemoteDataSource {
    override suspend fun refresh(
        deviceId: String,
        refresh: DeviceRefreshRequestDto,
    ) {
        // An update, not a set: the rules let the phone write these two children only.
        realtimeDatabase.update(
            path = "devices/$deviceId",
            values = ProtocolJson.encodeToJsonElement(
                serializer = DeviceRefreshRequestDto.serializer(),
                value = refresh,
            ).jsonObject,
        )
    }

    override fun fcmToken(deviceId: String): Flow<String?> {
        return realtimeDatabase.observe(path = "devices/$deviceId/fcmToken")
            .map { node -> (node as? JsonPrimitive)?.contentOrNull }
    }

    override fun exists(deviceId: String): Flow<Boolean> {
        return realtimeDatabase.observe(path = "devices/$deviceId")
            .map { node -> node != null }
            .distinctUntilChanged()
    }
}
