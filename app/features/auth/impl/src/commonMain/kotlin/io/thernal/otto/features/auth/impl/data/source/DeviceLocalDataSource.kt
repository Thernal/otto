package io.thernal.otto.features.auth.impl.data.source

import io.thernal.otto.core.protocol.Platform

/** This phone as the Mac sees it in a claim. */
interface DeviceLocalDataSource {
    /** The hardware model, "Pixel 9": shown small under the phone's name. */
    val model: String

    val platform: Platform

    /** The device's P-256 public key (SPKI, base64), made once in the platform's key store. */
    suspend fun publicKey(): String

    /** [data] signed with that key (SHA-256 with ECDSA), DER, base64. */
    suspend fun sign(data: ByteArray): String
}

/** The device of the platform this is compiled for. */
expect fun platformDeviceLocalDataSource(): DeviceLocalDataSource
