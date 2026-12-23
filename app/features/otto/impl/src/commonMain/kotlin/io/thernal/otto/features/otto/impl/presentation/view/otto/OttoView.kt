package io.thernal.otto.features.otto.impl.presentation.view.otto

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarKind
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarMessage
import io.thernal.otto.core.designsystem.overlay.api.presentation.snackbar.LocalSnackbarManager
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.core.presentation.api.compose.effect.CollectEffects
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.string.LocalStringLookup
import io.thernal.otto.core.presentation.api.string.load
import io.thernal.otto.core.presentation.api.viewmodel.creation.createViewModel
import io.thernal.otto.features.auth.api.presentation.navigation.AuthSharedRoute
import io.thernal.otto.features.commands.api.presentation.check.rememberUserCheck
import io.thernal.otto.features.otto.api.presentation.navigation.OttoSharedRoute
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoEffect
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.rememberOttoFileShow
import org.jetbrains.compose.resources.getString
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_key_check_text
import otto.features.otto.impl.generated.resources.otto_key_check_title

/**
 * The chat with Otto. [isSearchOpened] opens it on the search; as a tab ([isTab]) it has no back key and is Otto's own
 * window where it runs in one.
 */
@Composable
internal fun OttoView(
    isSearchOpened: Boolean = false,
    isTab: Boolean = false,
) {
    val viewModel = createViewModel<OttoViewModel>()
    val store = viewModel.store
    val navigator = LocalNavigator.current
    val snackbarManager = LocalSnackbarManager.current
    val lookup = LocalStringLookup.current
    val showFile = rememberOttoFileShow()
    val userCheck = rememberUserCheck()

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

            is OttoEffect.OpenFile -> showFile(effect.file, effect.path)

            is OttoEffect.CheckSayKey -> {
                val isConfirmed = userCheck.confirm(
                    title = getString(Res.string.otto_key_check_title),
                    subtitle = getString(Res.string.otto_key_check_text, effect.key.label),
                )
                if (isConfirmed) {
                    store.postIntent(OttoIntent.SayKeyConfirmed(messageId = effect.messageId, key = effect.key))
                }
            }
        }
    }

    if (isSearchOpened) {
        LaunchedEffect(Unit) { store.postIntent(OttoIntent.OpenSearch) }
    }

    OttoContent(
        state = store.collectAsState(),
        hasBack = !isTab,
        onIntent = { intent -> store.postIntent(intent) },
        callbacks = OttoCallbacks(
            onBack = { navigator.popBack() },
            onPairAgain = { navigator.push(AuthSharedRoute.PairAgain) },
            onChat = { navigator.push(OttoSharedRoute()) },
            onSearch = { navigator.push(OttoSharedRoute(isSearch = true)) },
        ),
    )
}
