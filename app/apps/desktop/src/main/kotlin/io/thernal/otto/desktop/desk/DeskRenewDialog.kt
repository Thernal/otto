package io.thernal.otto.desktop.desk

import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** Asks before Otto's session is renewed, and says what happens. */
@Composable
internal fun DeskRenewDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DsText(text = "Renew Otto's session?", style = DsTheme.typography.heading, color = DsTheme.colors.content01) },
        text = {
            DsText(
                text = "Otto writes its handoff, then a new session starts. The chat and the tasks stay.",
                style = DsTheme.typography.body,
                color = DsTheme.colors.content02,
            )
        },
        confirmButton = {
            DsButton(onClick = onConfirm, size = DsButtonSize.small) { DsText(text = "Renew session") }
        },
        dismissButton = {
            DsButton(onClick = onDismiss, emphasis = DsButtonEmphasis.quiet, size = DsButtonSize.small) { DsText(text = "Cancel") }
        },
        containerColor = DsTheme.colors.background02,
    )
}
