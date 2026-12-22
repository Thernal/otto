package io.thernal.otto.features.otto.impl.presentation.view.otto.mapper

import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMacItem
import io.thernal.otto.core.designsystem.foundation.format.age
import io.thernal.otto.features.sessions.api.domain.model.Mac
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

internal fun Mac.toOttoMacItem(
    now: Instant,
    timeZone: TimeZone,
): OttoMacItem {
    return OttoMacItem(
        name = name,
        isOnline = isOnline(now = now),
        age = age(at = Instant.fromEpochMilliseconds(lastSeenAt), now = now, timeZone = timeZone),
    )
}
