package io.thernal.otto.features.otto.impl.presentation.view.otto.contract

import io.thernal.otto.core.presentation.api.string.UiString
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoEffect

sealed interface OttoEffect {
    /** A line under the screen: what went wrong, or — not [isError] — that what was asked for is on its way. */
    data class Message(
        val text: UiString,
        val isError: Boolean = true,
    ) : OttoEffect
}
