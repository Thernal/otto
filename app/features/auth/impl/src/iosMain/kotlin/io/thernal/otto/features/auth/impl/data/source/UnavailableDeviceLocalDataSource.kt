package io.thernal.otto.features.auth.impl.data.source

import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.protocol.Platform
import platform.UIKit.UIDevice

actual fun platformDeviceLocalDataSource(): DeviceLocalDataSource {
    return UnavailableDeviceLocalDataSource
}

/** The Secure Enclave key is not written yet: pairing on iOS fails here. */
internal object UnavailableDeviceLocalDataSource : DeviceLocalDataSource {
    override val model: String
        get() = UIDevice.currentDevice.model

    override val platform: Platform
        get() = Platform.Ios

    override suspend fun publicKey(): String {
        throw Failure(message = "The device key is not available on iOS yet.")
    }

    override suspend fun sign(data: ByteArray): String {
        throw Failure(message = "The device key is not available on iOS yet.")
    }
}
