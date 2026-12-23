package io.thernal.otto.features.settings.impl.presentation.view.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtAction
import io.thernal.otto.core.designsystem.components.ot.OtActions
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.ot.OtField
import io.thernal.otto.core.designsystem.components.ot.otDialogPlace
import io.thernal.otto.core.designsystem.components.ot.otDialogStyle
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.ot.OtType
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.overlay.api.presentation.dialog.OverlayDialog
import io.thernal.otto.core.presentation.api.string.resolve
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.RenameDraft
import org.jetbrains.compose.resources.stringResource
import otto.features.settings.impl.generated.resources.Res
import otto.features.settings.impl.generated.resources.settings_cancel
import otto.features.settings.impl.generated.resources.settings_rename_label
import otto.features.settings.impl.generated.resources.settings_rename_save
import otto.features.settings.impl.generated.resources.settings_rename_title

/** The name being typed for a device; Enter saves it. A name over 40 characters is refused by the logic, with its reason. */
@Composable
internal fun RenameDialog(
    draft: RenameDraft?,
    onChange: (String) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    OverlayDialog(
        isVisible = draft != null,
        onDismissRequest = onCancel,
        modifier = Modifier.otDialogPlace(),
        style = otDialogStyle(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(OtSpace.s16),
            verticalArrangement = Arrangement.spacedBy(OtSpace.s12),
        ) {
            BasicText(
                text = stringResource(Res.string.settings_rename_title),
                style = OtTheme.type.read.copy(color = OtTheme.colors.content01, fontWeight = OtType.Semibold),
            )
            OtField(
                value = draft?.text.orEmpty(),
                onValue = onChange,
                placeholder = stringResource(Res.string.settings_rename_label),
                modifier = Modifier.fillMaxWidth(),
                onEnter = onSave,
            )
            draft?.error?.let { error ->
                BasicText(
                    text = error.resolve(),
                    style = OtTheme.type.small.copy(color = OtTheme.colors.dangerText),
                )
            }
            OtActions(
                actions = listOf(
                    OtAction(
                        label = stringResource(Res.string.settings_cancel),
                        emphasis = OtEmphasis.Secondary,
                        onClick = onCancel,
                    ),
                    OtAction(
                        label = stringResource(Res.string.settings_rename_save),
                        emphasis = OtEmphasis.Primary,
                        onClick = onSave,
                    ),
                ),
                modifier = Modifier.padding(top = OtSpace.s4),
            )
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
