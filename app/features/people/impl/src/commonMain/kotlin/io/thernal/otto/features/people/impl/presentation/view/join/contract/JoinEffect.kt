package io.thernal.otto.features.people.impl.presentation.view.join.contract

import io.thernal.otto.core.presentation.api.string.UiString

sealed interface JoinEffect {
    data class Message(val text: UiString) : JoinEffect

    /** A computer that joins asks the phone's owner first; then the view sends `Confirmed`. */
    data object Check : JoinEffect
}
