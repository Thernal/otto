package io.thernal.otto.features.sessions.api.domain.model

import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** A Mac whose daemon reaches the phone; [aliases] maps each alias to its account id. */
data class Mac(
    val id: String,
    val name: String,
    val aliases: Map<String, String>,
    val lastSeenAt: Long,
    /** The phone adb lists on it, for phone tests; `null` when none is connected. */
    val testPhone: String? = null,
) {
    /** A Mac writes itself every 5 minutes: one not seen for two of them, and a minute over, is taken as off. */
    fun isOnline(now: Instant): Boolean {
        return now - Instant.fromEpochMilliseconds(lastSeenAt) < OFFLINE_AFTER
    }
}

private val OFFLINE_AFTER = 11.minutes
