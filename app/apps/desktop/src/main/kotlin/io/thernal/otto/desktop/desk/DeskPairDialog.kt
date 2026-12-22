package io.thernal.otto.desktop.desk

import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import io.thernal.otto.core.daemon.PairEvent
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.coroutines.flow.Flow

/** Add a device: the pairing's QR in a dialog, closed with Done. */
@Composable
internal fun DeskPairDialog(
    pair: () -> Flow<PairEvent>,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DsText(text = "Pair a phone", style = DsTheme.typography.heading, color = DsTheme.colors.content01) },
        text = { DeskPairPanel(pair = pair) },
        confirmButton = {
            DsButton(onClick = onDismiss, emphasis = DsButtonEmphasis.quiet, size = DsButtonSize.small) { DsText(text = "Done") }
        },
        containerColor = DsTheme.colors.background02,
    )
}
