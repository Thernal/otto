package io.thernal.otto.core.platform.api.domain

/**
 * The time on the database's server, in epoch milliseconds. What the rules compare with `now` — a command's
 * `issuedAt`, an upload's `createdAt` — is stamped with it, so a phone whose clock is off is not refused.
 */
fun interface ServerClock {
    suspend fun now(): Long
}
