package io.thernal.otto.features.people.impl.presentation.view.invite.contract

sealed interface InviteIntent {
    data class Choose(val macId: String) : InviteIntent

    data object Retry : InviteIntent
}
