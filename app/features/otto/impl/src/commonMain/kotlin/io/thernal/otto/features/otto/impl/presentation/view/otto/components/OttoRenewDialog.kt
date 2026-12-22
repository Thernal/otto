package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_cancel
import otto.features.otto.impl.generated.resources.otto_renew_confirm
import otto.features.otto.impl.generated.resources.otto_renew_text
import otto.features.otto.impl.generated.resources.otto_renew_title
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.overlay.api.presentation.dialog.OverlayDialog
import org.jetbrains.compose.resources.stringResource

/**
 * Asks before Otto starts over: a new session drops all Otto keeps in mind, and a menu item is easy to touch by
 * mistake. The only confirm of the chat — what can be taken back is not asked about.
 */
@Composable
internal fun OttoRenewDialog(
    isVisible: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val space = DsTheme.space

    OverlayDialog(isVisible = isVisible, onDismissRequest = onDismiss) {
        DsText(text = stringResource(Res.string.otto_renew_title), style = DsTheme.typography.title)
        DsText(
            text = stringResource(Res.string.otto_renew_text),
            style = DsTheme.typography.body,
            color = DsTheme.colors.content02,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(space = space.space8, alignment = Alignment.End),
        ) {
            DsButton(onClick = onDismiss, emphasis = DsButtonEmphasis.quiet) {
                DsText(text = stringResource(Res.string.otto_cancel))
            }
            DsButton(onClick = onConfirm) {
                DsText(text = stringResource(Res.string.otto_renew_confirm))
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    OttoRenewDialog(isVisible = true, onConfirm = {}, onDismiss = {})
}
