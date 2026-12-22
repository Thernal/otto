package io.thernal.otto.features.auth.impl.data.source

import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.protocol.Platform

actual fun platformDeviceLocalDataSource(): DeviceLocalDataSource {
    return DesktopDeviceLocalDataSource
}

/**
 * This computer as a paired device. Its P-256 key is still the desktop app's own (the remote mode's), so pairing
 * through this feature fails here until that key moves into it.
 */
internal object DesktopDeviceLocalDataSource : DeviceLocalDataSource {
    override val model: String
        get() = "${System.getProperty("os.name")} ${System.getProperty("os.version")}"

    override val platform: Platform
        get() = Platform.Desktop

    override suspend fun publicKey(): String {
        throw Failure(message = "The device key is not available on the desktop yet.")
    }

    override suspend fun sign(data: ByteArray): String {
        throw Failure(message = "The device key is not available on the desktop yet.")
    }
}
