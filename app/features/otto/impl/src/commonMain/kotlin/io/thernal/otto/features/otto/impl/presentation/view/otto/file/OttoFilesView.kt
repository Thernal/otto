package io.thernal.otto.features.otto.impl.presentation.view.otto.file

import androidx.compose.runtime.Composable
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarKind
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarMessage
import io.thernal.otto.core.designsystem.overlay.api.presentation.snackbar.LocalSnackbarManager
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.core.presentation.api.compose.effect.CollectEffects
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.store.store
import io.thernal.otto.core.presentation.api.viewmodel.creation.createAssistedViewModel
import io.thernal.otto.features.otto.api.presentation.navigation.OttoFilesSharedRoute
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract.OttoFilesEffect
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.rememberOttoFileShow
import org.jetbrains.compose.resources.stringResource
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_file_corrupt
import otto.features.otto.impl.generated.resources.otto_file_not_opened

/** The files agents handed the owner. */
@Composable
internal fun OttoFilesView(route: OttoFilesSharedRoute) {
    val viewModel = createAssistedViewModel<OttoFilesViewModel, OttoFilesViewModel.Factory> {
        create(fileId = route.fileId)
    }
    val store = viewModel.store
    val navigator = LocalNavigator.current
    val snackbarManager = LocalSnackbarManager.current
    val showFile = rememberOttoFileShow()
    val corrupt = stringResource(Res.string.otto_file_corrupt)
    val notOpened = stringResource(Res.string.otto_file_not_opened)

    store.CollectEffects { effect ->
        when (effect) {
            is OttoFilesEffect.Opened -> showFile(effect.file, effect.path)

            is OttoFilesEffect.NotOpened -> snackbarManager.show(
                SnackbarMessage(
                    text = if (effect.isCorrupt) {
                        corrupt
                    } else {
                        notOpened
                    },
                    kind = SnackbarKind.Error,
                ),
            )
        }
    }

    OttoFilesContent(
        state = store.collectAsState(),
        onIntent = { intent -> store.postIntent(intent) },
        onBack = { navigator.popBack() },
    )
}
