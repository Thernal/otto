package io.thernal.otto.features.otto.impl.domain.model

/** What became of Run or Decline. [Blocked] never left the phone; [Refused] is the Mac's reason. */
sealed interface OttoActionOutcome {
    data object Taken : OttoActionOutcome

    data class Refused(
        val error: String,
    ) : OttoActionOutcome

    data class Blocked(
        val reason: OttoActionBlock,
    ) : OttoActionOutcome

    data object Unanswered : OttoActionOutcome
}
