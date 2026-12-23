package io.thernal.otto.features.sessions.impl.presentation.view.group.components

import androidx.compose.runtime.Composable
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarKind
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarMessage
import io.thernal.otto.core.designsystem.overlay.api.presentation.snackbar.LocalSnackbarManager
import io.thernal.otto.core.presentation.api.compose.effect.CollectEffects
import io.thernal.otto.core.presentation.api.string.LocalStringLookup
import io.thernal.otto.core.presentation.api.string.load
import io.thernal.otto.features.sessions.impl.presentation.view.group.GroupViewModel
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupEffect

/** Says in a line under the screen what did not get to the session. */
@Composable
internal fun GroupFailures(viewModel: GroupViewModel) {
    val snackbarManager = LocalSnackbarManager.current
    val lookup = LocalStringLookup.current

    viewModel.store.CollectEffects { effect ->
        when (effect) {
            is GroupEffect.Failed -> snackbarManager.show(
                SnackbarMessage(text = effect.reason.load(lookup), kind = SnackbarKind.Error),
            )
        }
    }
}
