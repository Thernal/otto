package io.thernal.otto.features.people.impl.presentation.view.join.contract

sealed interface JoinIntent {
    data class ChangeName(val text: String) : JoinIntent

    data class Choose(val macId: String) : JoinIntent

    data object Join : JoinIntent

    /** The owner was checked. */
    data object Confirmed : JoinIntent
}
