package io.thernal.otto.features.auth.impl.presentation.view.signin.contract

sealed interface SignInIntent {
    data object ContinueWithGoogle : SignInIntent
}
