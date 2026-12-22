package io.thernal.otto.features.auth.impl.presentation.view.signin

import io.thernal.otto.features.auth.impl.domain.repository.AuthRepository
import io.thernal.otto.features.auth.impl.presentation.view.signin.contract.SignInEffect
import io.thernal.otto.features.auth.impl.presentation.view.signin.contract.SignInIntent
import io.thernal.otto.features.auth.impl.presentation.view.signin.contract.SignInState
import otto.features.auth.impl.generated.resources.Res
import otto.features.auth.impl.generated.resources.auth_sign_in_failed
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.core.presentation.api.string.ui

/** Signing in moves nothing here: the auth guard takes the user on when the session changes. */
internal class SignInLogic(
    private val authRepository: AuthRepository,
) : Logic<SignInState, SignInIntent, SignInEffect> {
    private typealias Scope = StoreScope<SignInState, SignInEffect>

    override fun Scope.onIntent(intent: SignInIntent) {
        when (intent) {
            SignInIntent.ContinueWithGoogle -> signIn()
        }
    }

    private fun Scope.signIn() {
        if (state.isSigningIn) {
            return
        }
        setState { copy(isSigningIn = true) }
        launch {
            safeCall { authRepository.signIn() }
                .onSuccess { isSignedIn ->
                    if (!isSignedIn) {
                        setState { copy(isSigningIn = false) }
                    }
                }
                .onFailure {
                    setState { copy(isSigningIn = false) }
                    emit(SignInEffect.Message(Res.string.auth_sign_in_failed.ui()))
                }
        }
    }
}
