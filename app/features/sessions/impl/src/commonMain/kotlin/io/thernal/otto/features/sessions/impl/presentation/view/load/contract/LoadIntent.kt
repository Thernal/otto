package io.thernal.otto.features.sessions.impl.presentation.view.load.contract

sealed interface LoadIntent {
    /** The load of [macId] is shown from now on. */
    data class Choose(
        val macId: String,
    ) : LoadIntent

    /** [topic] runs [on] a computer's id, or `own`; empty takes the agreement back. */
    data class Agree(
        val topic: String,
        val on: String,
    ) : LoadIntent
}
