package io.thernal.otto.features.auth.impl.presentation.view.signin.preview

import io.thernal.otto.features.auth.impl.presentation.view.signin.contract.SignInState
import androidx.compose.ui.tooling.preview.PreviewParameterProvider

internal class SignInStatePreviewProvider : PreviewParameterProvider<SignInState> {
    override val values: Sequence<SignInState> = sequenceOf(SignInState(), SignInState(isSigningIn = true))
}
