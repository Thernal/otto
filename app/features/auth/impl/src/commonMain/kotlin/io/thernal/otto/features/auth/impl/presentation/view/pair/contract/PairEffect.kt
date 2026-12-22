package io.thernal.otto.features.auth.impl.presentation.view.pair.contract

import io.thernal.otto.core.presentation.api.string.UiString

sealed interface PairEffect {
    data class Message(
        val text: UiString,
    ) : PairEffect

    data class Paired(
        val isKeyPinned: Boolean,
    ) : PairEffect

    /** The camera read a desktop's `otto://add?…` link: it is for the screen that opened this one. */
    data class AddLink(
        val link: String,
    ) : PairEffect
}
