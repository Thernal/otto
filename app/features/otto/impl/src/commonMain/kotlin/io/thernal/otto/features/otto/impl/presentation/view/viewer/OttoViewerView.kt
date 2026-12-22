package io.thernal.otto.features.otto.impl.presentation.view.viewer

import androidx.compose.runtime.Composable
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarKind
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarMessage
import io.thernal.otto.core.designsystem.overlay.api.presentation.snackbar.LocalSnackbarManager
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.viewmodel.creation.createAssistedViewModel
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_file_not_shared
import io.thernal.otto.features.otto.impl.presentation.navigation.OttoViewerRoute
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.rememberOttoFileOpener
import io.thernal.otto.features.otto.impl.presentation.view.viewer.components.OttoViewerBarCallbacks
import org.jetbrains.compose.resources.stringResource

/** A saved text or markdown file, read in the app; Share hands the file itself to another app. */
@Composable
internal fun OttoViewerView(route: OttoViewerRoute) {
    val viewModel = createAssistedViewModel<OttoViewerViewModel, OttoViewerViewModel.Factory> {
        create(fileId = route.fileId)
    }
    val state = viewModel.store.collectAsState()
    val navigator = LocalNavigator.current
    val snackbarManager = LocalSnackbarManager.current
    val opener = rememberOttoFileOpener()
    val notShared = stringResource(Res.string.otto_file_not_shared)

    OttoViewerContent(
        state = state,
        name = route.name,
        kind = route.kind,
        callbacks = OttoViewerBarCallbacks(
            onBack = { navigator.popBack() },
            onShare = {
                val path = state.value.path
                if (path == null || !opener.share(path = path, name = route.name, mime = route.mime)) {
                    snackbarManager.show(SnackbarMessage(text = notShared, kind = SnackbarKind.Error))
                }
            },
        ),
    )
}
