package io.thernal.otto.desktop.desk

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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

/**
 * The name being typed for [folder], kept on this desktop; Enter saves it. An empty name, or the computer's own, gives
 * the folder back the computer's ([onSave] with `null`).
 */
@Composable
internal fun DeskFolderRenameDialog(
    folder: DeskFolder,
    onSave: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember(folder.key) { mutableStateOf(folder.name) }
    val save = {
        val name = text.lineSequence().joinToString(" ").trim()
        onSave(name.takeIf { it.isNotEmpty() && it != folder.repoName })
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DsText(text = "Rename folder", style = DsTheme.typography.heading, color = DsTheme.colors.content01) },
        text = {
            DsTextField(
                text = rememberUpdatedState(text),
                onChange = { text = it },
                label = "Name",
                hint = "Empty gives back “${folder.repoName}”",
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
            )
        },
        confirmButton = {
            DsButton(onClick = save, size = DsButtonSize.small) { DsText(text = "Save") }
        },
        dismissButton = {
            DsButton(onClick = onDismiss, emphasis = DsButtonEmphasis.quiet, size = DsButtonSize.small) {
                DsText(text = "Cancel")
            }
        },
        containerColor = DsTheme.colors.background02,
    )
}
