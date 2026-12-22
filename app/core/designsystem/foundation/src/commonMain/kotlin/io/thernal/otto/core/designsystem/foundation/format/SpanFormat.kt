package io.thernal.otto.core.designsystem.foundation.format

import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** How long something took: "40s", "52m", "2h 10m". */
fun span(duration: Duration): String {
    return when {
        duration < 1.minutes -> "${duration.inWholeSeconds}s"
        duration < 1.hours -> "${duration.inWholeMinutes}m"
        else -> "${duration.inWholeHours}h ${duration.inWholeMinutes % MINUTES_IN_HOUR}m"
    }
}

private const val MINUTES_IN_HOUR = 60
