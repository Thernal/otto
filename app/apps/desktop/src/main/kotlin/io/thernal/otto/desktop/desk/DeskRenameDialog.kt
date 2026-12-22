package io.thernal.otto.desktop.desk

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.ImeAction
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.field.DsTextField
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.protocol.DeviceNames
import io.thernal.otto.desktop.Outcome
import kotlinx.coroutines.launch

/** The name being typed for [device]; Enter saves it, a name the protocol refuses (over 40 characters, empty) is said in the field. */
@Composable
internal fun DeskRenameDialog(
    device: DeskDevice,
    onSave: suspend (String) -> Outcome,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(device.name) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val isValid = DeviceNames.valid(text) != null
    val save = {
        scope.launch {
            when (val outcome = onSave(text)) {
                Outcome.Done -> onDismiss()
                is Outcome.Failed -> problem = outcome.reason
            }
        }
        Unit
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DsText(text = "Rename ${device.name}", style = DsTheme.typography.heading, color = DsTheme.colors.content01) },
        text = {
            DsTextField(
                text = rememberUpdatedText(text),
                onChange = {
                    text = it
                    problem = null
                },
                label = "Name",
                error = problem ?: if (isValid) null else "A name is 1 to ${DeviceNames.MAX_LENGTH} characters",
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (isValid) save() }),
            )
        },
        confirmButton = {
            DsButton(onClick = { save() }, size = DsButtonSize.small, enabled = isValid) { DsText(text = "Rename") }
        },
        dismissButton = {
            DsButton(onClick = onDismiss, emphasis = DsButtonEmphasis.quiet, size = DsButtonSize.small) { DsText(text = "Cancel") }
        },
        containerColor = DsTheme.colors.background02,
    )
}

@Composable
private fun rememberUpdatedText(text: String) = androidx.compose.runtime.rememberUpdatedState(text)
