package io.thernal.otto.core.daemon

/** How a command run on the Mac ended: the daemon's [Done.message], or the [Failed.reason] it could not. */
sealed interface CommandResult {
    /** The daemon ran it; [message] is its output, possibly empty. */
    data class Done(val message: String) : CommandResult

    /** The daemon refused it, could not run it or is too old to know commands; [reason] is in words to show. */
    data class Failed(val reason: String) : CommandResult
}
