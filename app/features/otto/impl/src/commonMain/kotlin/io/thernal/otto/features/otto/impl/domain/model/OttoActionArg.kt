package io.thernal.otto.features.otto.impl.domain.model

/** One whole argument of the program. */
sealed interface OttoActionArg {
    /** As it stands. */
    data class Value(
        val value: String,
    ) : OttoActionArg

    /** What the owner gives the input [id]. */
    data class Input(
        val id: String,
    ) : OttoActionArg
}
