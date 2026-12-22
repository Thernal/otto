package io.thernal.otto.features.settings.impl.domain.model

import io.thernal.otto.features.otto.api.domain.model.OttoSharedLocal

/**
 * A computer or a phone of the owner. [id] is the computer's `macId` or the phone's `deviceId`. [detail] is the host
 * name of a computer or the model of a phone, when known; [lastSeenAtMillis] is the last time it was heard from.
 * [isThisPhone] marks the phone in hand, [isOttoHere] the computer Otto runs on.
 */
data class Device(
    val id: String,
    val kind: DeviceKind,
    val name: String,
    val platform: DevicePlatform?,
    val detail: String?,
    val lastSeenAtMillis: Long,
    val isThisPhone: Boolean = false,
    val isOttoHere: Boolean = false,
    /** A local Otto's state, on a computer that runs one: its chat stays there, the phone sees its state alone. */
    val localOtto: OttoSharedLocal? = null,
    /** A computer's test phone: the phone adb lists on it; `null` when none is connected, and for a phone. */
    val testPhone: String? = null,
)
