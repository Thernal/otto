package io.thernal.otto.features.auth.impl.data.model

import io.thernal.otto.core.protocol.NameState
import io.thernal.otto.core.protocol.Platform
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** `/pairing/{node}/claim` as the phone writes it: `claimedAt` is the database's server-time placeholder. */
@Serializable
data class PairingClaimRequestDto(
    @SerialName("uid") val uid: String,
    @SerialName("deviceId") val deviceId: String,
    @SerialName("name") val name: String,
    @SerialName("named") val named: NameState,
    @SerialName("model") val model: String,
    @SerialName("platform") val platform: Platform,
    @SerialName("fcmToken") val fcmToken: String,
    @SerialName("publicKey") val publicKey: String,
    @SerialName("claimedAt") val claimedAt: JsonObject,
    @SerialName("proof") val proof: String,
)
