package io.thernal.otto.features.commands.api.domain.model

/** How a command ended on the Mac; [Unanswered] — the Mac did not take it, or did not finish it, in time. */
sealed interface CommandOutcome {
    /** [at]: when it was done, by the Mac's clock. */
    data class Done(
        val output: String?,
        val at: Long? = null,
    ) : CommandOutcome

    data class Failed(
        val error: String,
    ) : CommandOutcome

    /** Never run: the device is not paired, the signature or the time is wrong, or it ran before. */
    data class Rejected(
        val error: String,
    ) : CommandOutcome

    data object Unanswered : CommandOutcome
}
