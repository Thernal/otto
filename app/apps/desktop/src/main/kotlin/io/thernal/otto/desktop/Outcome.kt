package io.thernal.otto.desktop

/** How a press ended: the daemon took it, or refused it for [Failed.reason]. */
sealed interface Outcome {
    /** The daemon took it. */
    data object Done : Outcome

    /** The daemon refused it or could not be reached; [reason] is its word. */
    data class Failed(val reason: String) : Outcome
}
