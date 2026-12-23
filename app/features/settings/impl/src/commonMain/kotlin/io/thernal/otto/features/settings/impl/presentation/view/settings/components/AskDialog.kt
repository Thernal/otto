package io.thernal.otto.features.settings.impl.presentation.view.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtAction
import io.thernal.otto.core.designsystem.components.ot.OtActions
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.ot.otDialogPlace
import io.thernal.otto.core.designsystem.components.ot.otDialogStyle
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.ot.OtType
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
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
    OverlayDialog(
        isVisible = ask != null,
        onDismissRequest = onDismiss,
        modifier = Modifier.otDialogPlace(),
        style = otDialogStyle(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(OtSpace.s16),
            verticalArrangement = Arrangement.spacedBy(OtSpace.s12),
        ) {
            BasicText(
                text = shown?.title.orEmpty(),
                style = OtTheme.type.read.copy(color = OtTheme.colors.content01, fontWeight = OtType.Semibold),
            )
            BasicText(
                text = shown?.text.orEmpty(),
                style = OtTheme.type.body.copy(color = OtTheme.colors.content04),
            )
            OtActions(
                actions = listOf(
                    OtAction(
                        label = stringResource(Res.string.settings_cancel),
                        emphasis = OtEmphasis.Secondary,
                        onClick = onDismiss,
                    ),
                    OtAction(label = shown?.action.orEmpty(), emphasis = OtEmphasis.Primary, onClick = onConfirm),
                ),
                modifier = Modifier.padding(top = OtSpace.s4),
            )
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
