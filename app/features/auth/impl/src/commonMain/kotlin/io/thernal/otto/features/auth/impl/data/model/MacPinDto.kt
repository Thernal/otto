package io.thernal.otto.features.auth.impl.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A Mac's keys as the phone keeps its pin: the protocol's `keys`, taken at a pairing whose QR showed [kid]. */
@Serializable
data class MacPinDto(
    @SerialName("kid") val kid: String,
    @SerialName("seal") val seal: String,
    @SerialName("sign") val sign: String,
)
