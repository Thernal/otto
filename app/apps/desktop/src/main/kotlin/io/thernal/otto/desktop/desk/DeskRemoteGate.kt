package io.thernal.otto.desktop.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.components.ot.OtButton
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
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
    modifier: Modifier = Modifier,
) {
    if (status is RemoteStatus.Active || status is RemoteStatus.Off) {
        return
    }
    Box(
        modifier = modifier.fillMaxSize().background(OtTheme.colors.background01),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(OtSpace.s16),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (status) {
                RemoteStatus.SignedOut -> SignIn(text = null, onSignIn = onSignIn)
                is RemoteStatus.Failed -> SignIn(text = status.reason, onSignIn = onSignIn)
                RemoteStatus.SigningIn -> BasicText("Waiting for Google in your browser…", style = OtTheme.type.body.copy(color = OtTheme.colors.content03, textAlign = TextAlign.Center))
                is RemoteStatus.NeedsAdding -> {
                    BasicText("Add this computer from your phone", style = OtTheme.type.lead.copy(color = OtTheme.colors.content01, textAlign = TextAlign.Center))
                    DeskQr(text = status.link, size = 224.dp)
                    BasicText("On the phone: Settings → Devices → Add a device, then scan this", style = OtTheme.type.body.copy(color = OtTheme.colors.content03, textAlign = TextAlign.Center))
                }
                RemoteStatus.Active, is RemoteStatus.Off -> Unit
            }
        }
    }
}

@Composable
private fun SignIn(text: String?, onSignIn: () -> Unit) {
    BasicText("No Otto daemon runs on this computer", style = OtTheme.type.lead.copy(color = OtTheme.colors.content01, textAlign = TextAlign.Center))
    BasicText("Sign in with Google, as on your phone, to read your computers' agents from here.", style = OtTheme.type.body.copy(color = OtTheme.colors.content03, textAlign = TextAlign.Center))
    text?.let { BasicText(it, style = OtTheme.type.body.copy(color = OtTheme.colors.content03, textAlign = TextAlign.Center)) }
    OtButton("Sign in with Google", onClick = onSignIn, emphasis = OtEmphasis.Primary)
}
