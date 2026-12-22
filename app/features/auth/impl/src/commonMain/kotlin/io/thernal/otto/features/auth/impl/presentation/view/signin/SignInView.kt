package io.thernal.otto.features.auth.impl.presentation.view.signin

import io.thernal.otto.features.auth.impl.presentation.view.signin.contract.SignInEffect
import androidx.compose.runtime.Composable
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarKind
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarMessage
import io.thernal.otto.core.designsystem.overlay.api.presentation.snackbar.LocalSnackbarManager
import io.thernal.otto.core.presentation.api.compose.effect.CollectEffects
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.string.LocalStringLookup
import io.thernal.otto.core.presentation.api.string.load
import io.thernal.otto.core.presentation.api.viewmodel.creation.createViewModel

@Composable
internal fun SignInView() {
    val viewModel = createViewModel<SignInViewModel>()
    val store = viewModel.store
    val snackbarManager = LocalSnackbarManager.current
    val lookup = LocalStringLookup.current

    store.CollectEffects { effect ->
        when (effect) {
            is SignInEffect.Message -> snackbarManager.show(
                SnackbarMessage(text = effect.text.load(lookup), kind = SnackbarKind.Error),
            )
        }
    }

    SignInContent(
        state = store.collectAsState(),
        onIntent = { intent -> store.postIntent(intent) },
    )
}
