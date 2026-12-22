package io.thernal.otto.features.otto.impl.presentation.view.otto.file

import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_file_no_app
import otto.features.otto.impl.generated.resources.otto_file_not_shared
import otto.features.otto.impl.generated.resources.otto_file_share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarKind
import io.thernal.otto.core.designsystem.overlay.api.domain.snackbar.SnackbarMessage
import io.thernal.otto.core.designsystem.overlay.api.presentation.snackbar.LocalSnackbarManager
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.features.otto.impl.presentation.navigation.OttoViewerRoute
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileItem
import org.jetbrains.compose.resources.stringResource

/**
 * Shows a file saved on this phone at the path it is given: text and markdown in the app's own viewer, any other type
 * by the app that opens it — and, when there is none, a line that says so with Share, to hand the file on.
 */
@Composable
internal fun rememberOttoFileShow(): (OttoFileItem, String) -> Unit {
    val navigator = LocalNavigator.current
    val snackbarManager = LocalSnackbarManager.current
    val opener = rememberOttoFileOpener()
    val noApp = stringResource(Res.string.otto_file_no_app)
    val share = stringResource(Res.string.otto_file_share)
    val notShared = stringResource(Res.string.otto_file_not_shared)

    return remember(navigator, snackbarManager, opener, noApp, share, notShared) {
        { file, path ->
            if (file.kind.isViewable) {
                navigator.push(
                    OttoViewerRoute(fileId = file.fileId, name = file.name, mime = file.mime, kind = file.kind),
                )
            } else if (!opener.open(path = path, name = file.name, mime = file.mime)) {
                snackbarManager.show(
                    SnackbarMessage(
                        text = noApp,
                        kind = SnackbarKind.Error,
                        actionLabel = share,
                        onAction = {
                            if (!opener.share(path = path, name = file.name, mime = file.mime)) {
                                snackbarManager.show(SnackbarMessage(text = notShared, kind = SnackbarKind.Error))
                            }
                        },
                    ),
                )
            }
        }
    }
}
