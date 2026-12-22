package io.thernal.otto.core.designsystem.foundation.format

import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * How far [at] is from [now], by the absolute difference — a past age and a future countdown read the same, the
 * caller picks the icon: "now" under a minute, "4m", "2h", "12d" under a hundred days, then the date ("12 Nov",
 * with the year when it is not this year's).
 */
fun age(
    at: Instant,
    now: Instant,
    timeZone: TimeZone,
): String {
    val difference = (now - at).absoluteValue
    return when {
        difference < 1.minutes -> "now"
        difference < 1.hours -> "${difference.inWholeMinutes}m"
        difference < 1.days -> "${difference.inWholeHours}h"
        difference < DAYS_SHOWN.days -> "${difference.inWholeDays}d"
        else -> date(at = at, now = now, timeZone = timeZone)
    }
}

/** The 24-hour time of day, "09:50". */
fun clock(
    at: Instant,
    timeZone: TimeZone,
): String {
    val time = at.toLocalDateTime(timeZone)
    return "${time.hour.twoDigits()}:${time.minute.twoDigits()}"
}

internal fun date(
    at: Instant,
    now: Instant,
    timeZone: TimeZone,
): String {
    val day = at.toLocalDateTime(timeZone).date
    val month = MONTHS[day.month.ordinal]
    return if (day.year == now.toLocalDateTime(timeZone).year) {
        "${day.day} $month"
    } else {
        "${day.day} $month ${day.year}"
    }
}

private fun Int.twoDigits(): String {
    return toString().padStart(2, '0')
}

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** Days stay days up to 99 ("12d" fits a 4 ch slot); from a hundred on the date is shorter to read. */
private const val DAYS_SHOWN = 100
