package io.thernal.otto.features.settings.impl.data.mapper

import io.thernal.otto.core.protocol.ComputerPlatform
import io.thernal.otto.core.protocol.DeviceDto
import io.thernal.otto.core.protocol.MacDto
import io.thernal.otto.core.protocol.Platform
import io.thernal.otto.features.otto.api.domain.model.OttoSharedLocal
import io.thernal.otto.features.settings.impl.domain.model.Device
import io.thernal.otto.features.settings.impl.domain.model.DeviceKind
import io.thernal.otto.features.settings.impl.domain.model.DevicePlatform

/** A daemon older than platforms is not shown with one: the row says only what is known. */
internal fun MacDto.toDevice(
    id: String,
    isOttoHere: Boolean,
    localOtto: OttoSharedLocal? = null,
): Device {
    return Device(
        id = id,
        kind = DeviceKind.Computer,
        name = name,
        platform = when (platform) {
            ComputerPlatform.Macos -> DevicePlatform.Macos
            ComputerPlatform.Linux -> DevicePlatform.Linux
            ComputerPlatform.Windows -> DevicePlatform.Windows
            null -> null
        },
        detail = host,
        testPhone = testPhone,
        lastSeenAtMillis = lastSeenAt,
        isOttoHere = isOttoHere,
        localOtto = localOtto,
    )
}

internal fun DeviceDto.toDevice(
    id: String,
    isThisPhone: Boolean,
): Device {
    return Device(
        id = id,
        kind = DeviceKind.Phone,
        name = name,
        platform = when (platform) {
            Platform.Android -> DevicePlatform.Android
            Platform.Ios -> DevicePlatform.Ios
            Platform.Desktop -> DevicePlatform.Desktop
        },
        detail = model,
        lastSeenAtMillis = lastSeenAt,
        isThisPhone = isThisPhone,
    )
}
