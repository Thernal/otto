package io.thernal.otto.features.auth.impl.data.source

import io.thernal.otto.features.auth.impl.data.model.DeviceRefreshRequestDto
import kotlinx.coroutines.flow.Flow

/**
 * This phone's `/devices/{deviceId}`, which the daemon writes when it pairs the phone and removes when it unpairs it.
 */
interface DeviceRemoteDataSource {
    suspend fun refresh(
        deviceId: String,
        refresh: DeviceRefreshRequestDto,
    )

    /** The push token stored for the device; empty once a computer found it dead. */
    fun fcmToken(deviceId: String): Flow<String?>

    fun exists(deviceId: String): Flow<Boolean>
}
