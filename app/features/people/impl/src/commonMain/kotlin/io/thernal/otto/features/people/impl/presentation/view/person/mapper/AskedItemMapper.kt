package io.thernal.otto.features.people.impl.presentation.view.person.mapper

import io.thernal.otto.core.designsystem.foundation.format.clock
import io.thernal.otto.core.designsystem.foundation.format.day
import io.thernal.otto.features.people.api.domain.model.PersonRequest
import io.thernal.otto.features.people.impl.presentation.view.person.model.AskedItem
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Today's by the time of day, the others by their day. */
internal fun PersonRequest.toAskedItem(
    now: Instant,
    timeZone: TimeZone,
): AskedItem {
    val at = Instant.fromEpochMilliseconds(createdAt)
    val isToday = at.toLocalDateTime(timeZone).date == now.toLocalDateTime(timeZone).date
    return AskedItem(
        id = id,
        command = command,
        state = state,
        error = error,
        at = if (isToday) {
            clock(at = at, timeZone = timeZone)
        } else {
            day(at = at, now = now, timeZone = timeZone)
        },
    )
}
