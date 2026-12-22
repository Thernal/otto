package io.thernal.otto.features.auth.impl.presentation.view.pair.components

import otto.features.auth.impl.generated.resources.Res
import otto.features.auth.impl.generated.resources.auth_pair_camera_allow
import otto.features.auth.impl.generated.resources.auth_pair_camera_ask_text
import otto.features.auth.impl.generated.resources.auth_pair_camera_ask_title
import otto.features.auth.impl.generated.resources.auth_pair_camera_off_text
import otto.features.auth.impl.generated.resources.auth_pair_camera_off_title
import otto.features.auth.impl.generated.resources.auth_pair_camera_open_settings
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.CameraOff
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.emptystate.DsEmptyState
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.tone.DsTone
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.permissions.api.domain.AppPermission
import io.thernal.otto.core.permissions.api.domain.PermissionStatus
import io.thernal.otto.core.permissions.api.domain.isGranted
import io.thernal.otto.core.permissions.api.presentation.rememberPermissionState
import org.jetbrains.compose.resources.stringResource

/**
 * The camera while it is allowed (or being asked for); otherwise why it is not, and the way to allow it. The
 * system prompt comes on its own the first time: the screen is there to scan.
 */
@Composable
internal fun PairScanner(
    onScan: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val camera = rememberPermissionState(AppPermission.Camera)
    val status = camera.status

    LaunchedEffect(Unit) {
        if (camera.status == PermissionStatus.NotDetermined) {
            camera.request()
        }
    }

    when {
        status.isGranted || status == PermissionStatus.NotDetermined -> PairViewfinder(
            isLive = status.isGranted,
            onScan = onScan,
            modifier = modifier,
        )

        status == PermissionStatus.ShouldShowRationale -> DsEmptyState(
            icon = Lucide.CameraOff,
            title = stringResource(Res.string.auth_pair_camera_ask_title),
            text = stringResource(Res.string.auth_pair_camera_ask_text),
            modifier = modifier.fillMaxWidth(),
            tone = DsTone.Bad,
        ) {
            DsButton(onClick = camera.request, emphasis = DsButtonEmphasis.secondary, size = DsButtonSize.small) {
                DsText(text = stringResource(Res.string.auth_pair_camera_allow))
            }
        }

        else -> DsEmptyState(
            icon = Lucide.CameraOff,
            title = stringResource(Res.string.auth_pair_camera_off_title),
            text = stringResource(Res.string.auth_pair_camera_off_text),
            modifier = modifier.fillMaxWidth(),
            tone = DsTone.Bad,
            // Restricted (iOS): a device policy, which no settings page of the app's changes.
            actions = if (status == PermissionStatus.Denied) {
                {
                    DsButton(
                        onClick = camera.openSettings,
                        emphasis = DsButtonEmphasis.secondary,
                        size = DsButtonSize.small,
                    ) {
                        DsText(text = stringResource(Res.string.auth_pair_camera_open_settings))
                    }
                }
            } else {
                null
            },
        )
    }
}

@DsPreview
@Composable
private fun Preview() {
    PairScanner(onScan = {})
}
