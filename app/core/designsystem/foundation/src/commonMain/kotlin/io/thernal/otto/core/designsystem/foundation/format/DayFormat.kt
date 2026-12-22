package io.thernal.otto.core.designsystem.foundation.format

import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime

/**
 * The day [at] is on, as a list's group head says it: "Today", "Yesterday", the weekday within the last week, else the
 * date ("12 Nov", with the year when it is not this year's).
 */
fun day(
    at: Instant,
    now: Instant,
    timeZone: TimeZone,
): String {
    val date = at.toLocalDateTime(timeZone).date
    val today = now.toLocalDateTime(timeZone).date
    return when (date.daysUntil(today)) {
        0 -> "Today"
        1 -> "Yesterday"
        in 2 until DAYS_IN_WEEK -> date.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }
        else -> date(at = at, now = now, timeZone = timeZone)
    }
}

private const val DAYS_IN_WEEK = 7
