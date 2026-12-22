package io.thernal.otto.features.settings.impl.presentation.view.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import otto.features.settings.impl.generated.resources.Res
import otto.features.settings.impl.generated.resources.settings_cancel
import otto.features.settings.impl.generated.resources.settings_rename_label
import otto.features.settings.impl.generated.resources.settings_rename_save
import otto.features.settings.impl.generated.resources.settings_rename_title
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.field.DsTextField
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.overlay.api.presentation.dialog.OverlayDialog
import io.thernal.otto.core.presentation.api.string.resolve
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.RenameDraft
import org.jetbrains.compose.resources.stringResource

/** The name being typed for a device; Enter saves it. A name over 40 characters is refused by the logic, with its reason. */
@Composable
internal fun RenameDialog(
    draft: RenameDraft?,
    onChange: (String) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    OverlayDialog(isVisible = draft != null, onDismissRequest = onCancel) {
        DsText(text = stringResource(Res.string.settings_rename_title), style = DsTheme.typography.title)
        DsTextField(
            text = rememberUpdatedState(draft?.text.orEmpty()),
            onChange = onChange,
            label = stringResource(Res.string.settings_rename_label),
            error = draft?.error?.resolve(),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onSave() }),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(space = DsTheme.space.space8, alignment = Alignment.End),
        ) {
            DsButton(onClick = onCancel, emphasis = DsButtonEmphasis.quiet) {
                DsText(text = stringResource(Res.string.settings_cancel))
            }
            DsButton(onClick = onSave) {
                DsText(text = stringResource(Res.string.settings_rename_save))
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    RenameDialog(
        draft = RenameDraft(deviceId = "d1", text = "Kitchen phone"),
        onChange = {},
        onSave = {},
        onCancel = {},
    )
}
