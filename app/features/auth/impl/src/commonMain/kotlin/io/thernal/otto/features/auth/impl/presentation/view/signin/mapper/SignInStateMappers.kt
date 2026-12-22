package io.thernal.otto.features.auth.impl.presentation.view.signin.mapper

import io.thernal.otto.features.auth.impl.presentation.view.signin.components.SignInButtonState
import io.thernal.otto.features.auth.impl.presentation.view.signin.contract.SignInState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import io.thernal.otto.core.presentation.api.compose.state.select

@Composable
internal fun State<SignInState>.toSignInButtonState(): State<SignInButtonState> {
    return select { screen -> SignInButtonState(isEnabled = !screen.isSigningIn) }
}
