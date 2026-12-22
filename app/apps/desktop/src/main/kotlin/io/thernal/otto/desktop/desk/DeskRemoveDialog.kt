package io.thernal.otto.desktop.desk

import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.desktop.Outcome
import kotlinx.coroutines.launch

/** Asks before [device] is removed, and says what happens; a refusal is said in the dialog. */
@Composable
internal fun DeskRemoveDialog(
    device: DeskDevice,
    onConfirm: suspend () -> Outcome,
    onDismiss: () -> Unit,
) {
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val what = if (device.kind == DeskDeviceKind.Phone) {
        "The phone stops getting Otto's pushes and has to be paired again to come back."
    } else {
        "The computer leaves the list; it comes back when its daemon runs again."
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DsText(text = "Remove ${device.name}?", style = DsTheme.typography.heading, color = DsTheme.colors.content01) },
        text = {
            DsText(text = problem ?: what, style = DsTheme.typography.body, color = DsTheme.colors.content02)
        },
        confirmButton = {
            DsButton(
                onClick = {
                    scope.launch {
                        when (val outcome = onConfirm()) {
                            Outcome.Done -> onDismiss()
                            is Outcome.Failed -> problem = outcome.reason
                        }
                    }
                },
                size = DsButtonSize.small,
            ) { DsText(text = "Remove") }
        },
        dismissButton = {
            DsButton(onClick = onDismiss, emphasis = DsButtonEmphasis.quiet, size = DsButtonSize.small) { DsText(text = "Cancel") }
        },
        containerColor = DsTheme.colors.background02,
    )
}
