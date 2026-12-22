package io.thernal.otto.desktop.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsThemeProvider
import io.thernal.otto.desktop.qr.DeskQr
import io.thernal.otto.desktop.remote.RemoteStatus

/**
 * What a desktop with no daemon on its computer shows until it can read: the sign-in with Google, then "Add this
 * computer from your phone" with the QR the phone scans in Settings → Devices → Add a device. Nothing for a status
 * that needs nothing of the owner ([RemoteStatus.Active], [RemoteStatus.Off]).
 */
@Composable
internal fun DeskRemoteGate(
    status: RemoteStatus,
    onSignIn: () -> Unit,
    isDark: Boolean,
    accentHue: Int,
    modifier: Modifier = Modifier,
) {
    if (status is RemoteStatus.Active || status is RemoteStatus.Off) {
        return
    }
    DsThemeProvider(isDark = isDark, accentHue = accentHue, textFont = DeskFont, isFlat = true) {
        Box(
            modifier = modifier.fillMaxSize().background(DsTheme.colors.background01),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(DsTheme.space.space16),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (status) {
                    RemoteStatus.SignedOut -> SignIn(text = null, onSignIn = onSignIn)
                    is RemoteStatus.Failed -> SignIn(text = status.reason, onSignIn = onSignIn)
                    RemoteStatus.SigningIn -> DsText(
                        text = "Waiting for Google in your browser…",
                        style = DsTheme.typography.body,
                        color = DsTheme.colors.content02,
                    )
                    is RemoteStatus.NeedsAdding -> {
                        DsText(text = "Add this computer from your phone", style = DsTheme.typography.title)
                        DeskQr(text = status.link, size = 224.dp)
                        DsText(
                            text = "On the phone: Settings → Devices → Add a device, then scan this",
                            style = DsTheme.typography.body,
                            color = DsTheme.colors.content02,
                        )
                    }
                    RemoteStatus.Active, is RemoteStatus.Off -> Unit
                }
            }
        }
    }
}

@Composable
private fun SignIn(text: String?, onSignIn: () -> Unit) {
    DsText(text = "No Otto daemon runs on this computer", style = DsTheme.typography.title)
    DsText(
        text = "Sign in with Google, as on your phone, to read your computers' agents from here.",
        style = DsTheme.typography.body,
        color = DsTheme.colors.content02,
    )
    text?.let { DsText(text = it, style = DsTheme.typography.body, color = DsTheme.colors.content02) }
    DsButton(onClick = onSignIn) { DsText(text = "Sign in with Google") }
}
