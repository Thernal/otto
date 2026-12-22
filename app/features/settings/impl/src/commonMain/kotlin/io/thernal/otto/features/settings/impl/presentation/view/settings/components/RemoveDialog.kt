package io.thernal.otto.features.settings.impl.presentation.view.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import otto.features.settings.impl.generated.resources.Res
import otto.features.settings.impl.generated.resources.settings_cancel
import otto.features.settings.impl.generated.resources.settings_remove
import otto.features.settings.impl.generated.resources.settings_remove_text
import otto.features.settings.impl.generated.resources.settings_remove_title
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.overlay.api.presentation.dialog.OverlayDialog
import org.jetbrains.compose.resources.stringResource

/** Asks before a device is removed: it is unpaired, and pairing is how it comes back. */
@Composable
internal fun RemoveDialog(
    name: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    OverlayDialog(isVisible = name != null, onDismissRequest = onDismiss) {
        DsText(
            text = stringResource(Res.string.settings_remove_title, name.orEmpty()),
            style = DsTheme.typography.title,
        )
        DsText(
            text = stringResource(Res.string.settings_remove_text),
            style = DsTheme.typography.body,
            color = DsTheme.colors.content02,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(space = DsTheme.space.space8, alignment = Alignment.End),
        ) {
            DsButton(onClick = onDismiss, emphasis = DsButtonEmphasis.quiet) {
                DsText(text = stringResource(Res.string.settings_cancel))
            }
            DsButton(onClick = onConfirm) {
                DsText(text = stringResource(Res.string.settings_remove))
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    RemoveDialog(name = "Kitchen phone", onConfirm = {}, onDismiss = {})
}
