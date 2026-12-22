package io.thernal.otto.core.daemon

/** A line of the daemon's `pair` op: the pairing it opened, then how it ended. */
sealed interface PairEvent {
    /** The pairing is open: [url] (`otto://pair?code=…&kid=…`) is what the QR carries, until [expiresAt] (millis). */
    data class Open(val code: String, val url: String, val expiresAt: Long) : PairEvent

    /** A phone claimed it and the daemon accepted it; [device] is the phone's id. */
    data class Paired(val device: String) : PairEvent

    /** The daemon turned the claim down, for [reason]. */
    data class Rejected(val reason: String) : PairEvent

    /** Nobody claimed it in time. */
    data object Expired : PairEvent
}
