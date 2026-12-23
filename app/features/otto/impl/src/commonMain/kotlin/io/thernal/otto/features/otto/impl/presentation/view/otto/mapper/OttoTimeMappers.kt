package io.thernal.otto.features.otto.impl.presentation.view.otto.mapper

import io.thernal.otto.core.designsystem.foundation.format.clock
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** The time of day; the date before it for a message not of [today] (an epoch day). */
internal fun Long.toOttoTime(
    timeZone: TimeZone,
    today: Long,
): String {
    val instant = Instant.fromEpochMilliseconds(this)
    val at = instant.toLocalDateTime(timeZone)
    val time = clock(at = instant, timeZone = timeZone)
    if (at.date.toEpochDays() == today) {
        return time
    }
    return at.day.twoDigits() + DATE_SEPARATOR + at.month.ordinal.plus(1).twoDigits() + " " + time
}

private fun Int.twoDigits(): String {
    return toString().padStart(length = 2, padChar = '0')
}

private const val DATE_SEPARATOR = "."
