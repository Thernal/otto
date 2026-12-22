package io.thernal.otto.features.home.impl.presentation.mapper

import io.thernal.otto.features.home.impl.presentation.model.Ago
import io.thernal.otto.features.home.impl.presentation.model.AgoUnit
import kotlin.time.Instant

/** How long before [now] the moment [at] was, in epoch milliseconds. */
internal fun agoOf(
    at: Long,
    now: Instant,
): Ago {
    val minutes = ((now.toEpochMilliseconds() - at) / MINUTE_MS).coerceAtLeast(0)
    return when {
        minutes < 1 -> Ago(count = 0, unit = AgoUnit.Now)
        minutes < MINUTES_IN_HOUR -> Ago(count = minutes, unit = AgoUnit.Minutes)
        minutes < MINUTES_IN_DAY -> Ago(count = minutes / MINUTES_IN_HOUR, unit = AgoUnit.Hours)
        else -> Ago(count = minutes / MINUTES_IN_DAY, unit = AgoUnit.Days)
    }
}

private const val MINUTE_MS = 60_000L
private const val MINUTES_IN_HOUR = 60L
private const val MINUTES_IN_DAY = 1_440L
