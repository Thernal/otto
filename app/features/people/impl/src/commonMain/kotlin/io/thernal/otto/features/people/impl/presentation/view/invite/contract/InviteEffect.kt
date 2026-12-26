package io.thernal.otto.features.people.impl.presentation.view.invite.contract

sealed interface InviteEffect {
    /** Somebody took the invitation: their page, with the number to compare. */
    data class Claimed(val personId: String) : InviteEffect
}
