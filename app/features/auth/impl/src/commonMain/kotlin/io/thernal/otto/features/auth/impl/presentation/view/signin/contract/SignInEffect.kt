package io.thernal.otto.features.auth.impl.presentation.view.signin.contract

import io.thernal.otto.core.presentation.api.string.UiString

sealed interface SignInEffect {
    data class Message(
        val text: UiString,
    ) : SignInEffect
}
