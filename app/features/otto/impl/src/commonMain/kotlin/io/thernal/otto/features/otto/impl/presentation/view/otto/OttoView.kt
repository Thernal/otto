package io.thernal.otto.features.otto.impl.presentation.view.otto

import androidx.compose.runtime.Composable
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarKind
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarMessage
import io.thernal.otto.core.designsystem.overlay.api.presentation.snackbar.LocalSnackbarManager
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.core.presentation.api.compose.effect.CollectEffects
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.core.presentation.api.string.LocalStringLookup
import io.thernal.otto.core.presentation.api.string.load
import io.thernal.otto.core.presentation.api.viewmodel.creation.createViewModel
import io.thernal.otto.features.otto.api.presentation.navigation.OttoFilesSharedRoute
import io.thernal.otto.features.otto.impl.presentation.view.otto.OttoView
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoEffect

/** Otto's own terminal; as a tab ([isTab]) it has no back key. */
@Composable
internal fun OttoView(isTab: Boolean = false) {
    val viewModel = createViewModel<OttoViewModel>()
    val store = viewModel.store
    val navigator = LocalNavigator.current
    val snackbarManager = LocalSnackbarManager.current
    val lookup = LocalStringLookup.current

    store.CollectEffects { effect ->
        when (effect) {
            is OttoEffect.Message -> snackbarManager.show(
                SnackbarMessage(
                    text = effect.text.load(lookup),
                    kind = if (effect.isError) {
                        SnackbarKind.Error
                    } else {
                        SnackbarKind.Info
                    },
                ),
            )
        }
    }

    OttoContent(
        state = store.collectAsState(),
        hasBack = !isTab,
        onIntent = { intent -> store.postIntent(intent) },
        callbacks = OttoCallbacks(
            onBack = { navigator.popBack() },
            onFiles = { navigator.push(OttoFilesSharedRoute()) },
        ),
    )
}
