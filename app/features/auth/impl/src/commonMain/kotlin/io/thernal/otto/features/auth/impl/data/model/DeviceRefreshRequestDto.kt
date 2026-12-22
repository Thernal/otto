package io.thernal.otto.features.auth.impl.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** The two fields of `/devices/{deviceId}` the phone writes; `lastSeenAt` is the database's server-time placeholder. */
@Serializable
data class DeviceRefreshRequestDto(
    @SerialName("fcmToken") val fcmToken: String,
    @SerialName("lastSeenAt") val lastSeenAt: JsonObject,
)
