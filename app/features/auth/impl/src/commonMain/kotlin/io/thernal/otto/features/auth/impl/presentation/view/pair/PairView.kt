package io.thernal.otto.features.auth.impl.presentation.view.pair

import io.thernal.otto.features.auth.impl.presentation.view.pair.contract.PairEffect
import io.thernal.otto.features.auth.impl.presentation.view.pair.contract.PairIntent
import otto.features.auth.impl.generated.resources.Res
import otto.features.auth.impl.generated.resources.auth_pair_key_pinned
import otto.features.auth.impl.generated.resources.auth_pair_key_unchecked
import androidx.compose.runtime.Composable
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarKind
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarMessage
import io.thernal.otto.core.designsystem.overlay.api.presentation.snackbar.LocalSnackbarManager
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.core.navigation.api.presentation.result.LocalNavigationResults
import io.thernal.otto.core.presentation.api.compose.effect.CollectEffects
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.string.LocalStringLookup
import io.thernal.otto.core.presentation.api.string.load
import io.thernal.otto.core.presentation.api.viewmodel.creation.createViewModel
import io.thernal.otto.features.auth.api.presentation.navigation.AuthSharedResults
import org.jetbrains.compose.resources.getString

/**
 * The first pairing, where the auth guard moves the user on and Back signs out; or, [isAgain], pairing again while
 * paired — to pin a Mac's keys — which goes back once paired.
 */
@Composable
internal fun PairView(isAgain: Boolean = false) {
    val viewModel = createViewModel<PairViewModel>()
    val store = viewModel.store
    val snackbarManager = LocalSnackbarManager.current
    val navigator = LocalNavigator.current
    val lookup = LocalStringLookup.current
    val results = LocalNavigationResults.current

    store.CollectEffects { effect ->
        when (effect) {
            is PairEffect.Message -> snackbarManager.show(
                SnackbarMessage(text = effect.text.load(lookup), kind = SnackbarKind.Error),
            )

            // Only a paired phone can add a desktop; the first pairing has nobody to sign it, so it ignores the link.
            is PairEffect.AddLink -> if (isAgain) {
                results.post(key = AuthSharedResults.AddDeviceLink, value = effect.link)
                navigator.popBack()
            }

            is PairEffect.Paired -> {
                if (!effect.isKeyPinned) {
                    val text = getString(Res.string.auth_pair_key_unchecked)
                    snackbarManager.show(SnackbarMessage(text = text, kind = SnackbarKind.Warning))
                } else if (isAgain) {
                    val text = getString(Res.string.auth_pair_key_pinned)
                    snackbarManager.show(SnackbarMessage(text = text, kind = SnackbarKind.Success))
                }
                if (isAgain) {
                    navigator.popBack()
                }
            }
        }
    }

    PairContent(
        state = store.collectAsState(),
        onIntent = { intent -> store.postIntent(intent) },
        isAgain = isAgain,
        onBack = if (isAgain) {
            { navigator.popBack() }
        } else {
            { store.postIntent(PairIntent.Back) }
        },
    )
}
