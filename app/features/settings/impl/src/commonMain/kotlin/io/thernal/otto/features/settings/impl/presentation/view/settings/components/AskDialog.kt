package io.thernal.otto.features.settings.impl.presentation.view.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import otto.features.settings.impl.generated.resources.Res
import otto.features.settings.impl.generated.resources.settings_cancel

/** A question before something that is not taken back at a tap: [action] is the word on its key. */
@Immutable
internal data class Ask(
    val title: String,
    val text: String,
    val action: String,
)

/** Asks [ask] while there is one; it stays drawn as the dialog leaves. */
@Composable
internal fun AskDialog(
    ask: Ask?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val last = remember { mutableStateOf(ask) }
    if (ask != null) {
        last.value = ask
    }
    val shown = last.value
    OverlayDialog(isVisible = ask != null, onDismissRequest = onDismiss) {
        DsText(text = shown?.title.orEmpty(), style = DsTheme.typography.title)
        DsText(
            text = shown?.text.orEmpty(),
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
                DsText(text = shown?.action.orEmpty())
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    AskDialog(
        ask = Ask(title = "Remove Kitchen phone?", text = "Pair it again to bring it back.", action = "Remove"),
        onConfirm = {},
        onDismiss = {},
    )
}
