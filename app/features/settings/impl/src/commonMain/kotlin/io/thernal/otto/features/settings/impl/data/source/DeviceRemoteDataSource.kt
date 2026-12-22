package io.thernal.otto.features.settings.impl.data.source

import io.thernal.otto.core.protocol.DeviceDto
import io.thernal.otto.core.protocol.MacDto
import kotlinx.coroutines.flow.Flow

/** `/macs` and `/devices`, read by the owner; a phone's name is the one field the owner writes there. */
interface DeviceRemoteDataSource {
    /** By the computer's id. */
    fun macs(): Flow<Map<String, MacDto>>

    /** By the phone's id. */
    fun devices(): Flow<Map<String, DeviceDto>>

    /** Writes `name` and `named: chosen` of `/devices/{deviceId}`. */
    suspend fun renamePhone(
        deviceId: String,
        name: String,
    )
}
