package io.thernal.otto.features.auth.impl.presentation.view.notify.components

import otto.features.auth.impl.generated.resources.Res
import otto.features.auth.impl.generated.resources.auth_notify_allow
import otto.features.auth.impl.generated.resources.auth_notify_not_now
import otto.features.auth.impl.generated.resources.auth_notify_open_settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.permissions.api.domain.AppPermission
import io.thernal.otto.core.permissions.api.domain.PermissionStatus
import io.thernal.otto.core.permissions.api.domain.isGranted
import io.thernal.otto.core.permissions.api.presentation.rememberPermissionState
import org.jetbrains.compose.resources.stringResource

/**
 * Asks for notifications, or opens the settings once Android stops asking. Allowed — already on arrival, from the
 * prompt or from the settings — the step is answered; refused, the user stays to try again or puts it off.
 */
@Composable
internal fun NotifyButtons(
    onAnswer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val notifications = rememberPermissionState(AppPermission.Notification)
    val status = notifications.status
    val isDenied = status == PermissionStatus.Denied

    LaunchedEffect(status.isGranted) {
        if (status.isGranted) {
            onAnswer()
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DsButton(
            onClick = if (isDenied) {
                notifications.openSettings
            } else {
                notifications.request
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            DsIcon(icon = Lucide.Bell, contentDescription = null)
            DsText(
                text = stringResource(
                    if (isDenied) {
                        Res.string.auth_notify_open_settings
                    } else {
                        Res.string.auth_notify_allow
                    },
                ),
            )
        }
        DsButton(onClick = onAnswer, emphasis = DsButtonEmphasis.quiet, size = DsButtonSize.small) {
            DsText(text = stringResource(Res.string.auth_notify_not_now))
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    NotifyButtons(onAnswer = {})
}
