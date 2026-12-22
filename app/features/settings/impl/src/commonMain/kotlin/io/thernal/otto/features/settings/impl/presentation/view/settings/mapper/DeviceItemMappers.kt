package io.thernal.otto.features.settings.impl.presentation.view.settings.mapper

import io.thernal.otto.features.settings.impl.domain.model.Device
import io.thernal.otto.features.settings.impl.presentation.view.settings.isRemovable
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.DeviceItem
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.DeviceSeen
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

internal fun Device.toDeviceItem(now: Instant): DeviceItem {
    val seen = seen(lastSeenAtMillis = lastSeenAtMillis, now = now)
    return DeviceItem(device = this, seen = seen, canRemove = isRemovable(isOnline = seen == DeviceSeen.Online))
}

/** A daemon writes every 5 minutes, so one heard from in the last 11 is online (the protocol's limit). */
internal fun seen(
    lastSeenAtMillis: Long,
    now: Instant,
): DeviceSeen {
    val age = now - Instant.fromEpochMilliseconds(lastSeenAtMillis)
    return when {
        age < ONLINE -> DeviceSeen.Online
        age < 1.hours -> DeviceSeen.Minutes(age.inWholeMinutes.toInt())
        age < 1.days -> DeviceSeen.Hours(age.inWholeHours.toInt())
        else -> DeviceSeen.Days(age.inWholeDays.toInt())
    }
}

private val ONLINE = 11.minutes
