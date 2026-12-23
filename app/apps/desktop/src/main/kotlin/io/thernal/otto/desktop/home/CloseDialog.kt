package io.thernal.otto.desktop.home

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.components.ot.OtButton
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.ot.otDialogStyle
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.overlay.api.presentation.dialog.OverlayDialog

/**
 * Asks what closing [ask]'s agents means: their rows hidden, the agents running on (Enter), or the agents ended and
 * archived. Esc or a press outside keeps everything as it was. overlay-kit's dialog, in the window's own tree.
 */
@Composable
fun CloseDialog(ask: CloseAsk, onCloseTabs: () -> Unit, onArchive: () -> Unit, onCancel: () -> Unit) {
    val colors = OtTheme.colors
    val agents = ask.terms.filter { it.kind != TermKind.Shell }
    val title = if (ask.terms.size == 1) "Close “${ask.terms.single().title}”?" else "Close ${ask.terms.size} terminals?"
    val what = if (agents.size == 1) "The agent" else "The ${agents.size} agents"
    val focus = remember { FocusRequester() }
    OverlayDialog(isVisible = true, onDismissRequest = onCancel, style = otDialogStyle()) {
        Column(
            Modifier
                .width(DIALOG_WIDTH)
                .focusRequester(focus)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Enter, Key.NumPadEnter -> onCloseTabs().let { true }
                        Key.Escape -> onCancel().let { true }
                        else -> false
                    }
                }
                .padding(OtSpace.s20),
            verticalArrangement = Arrangement.spacedBy(OtSpace.s8),
        ) {
            BasicText(title, style = OtTheme.type.lead.copy(color = colors.content01))
            BasicText(
                "$what keep${if (agents.size == 1) "s" else ""} running when only hidden: " +
                    "Waiting shows when it asks for you, and its project's menu brings it back. Archive ends it and keeps it in the archive.",
                style = OtTheme.type.body.copy(color = colors.content03),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = OtSpace.s12),
                horizontalArrangement = Arrangement.spacedBy(OtSpace.s8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OtButton("Cancel", onClick = onCancel, emphasis = OtEmphasis.Ghost)
                Spacer(Modifier.weight(1f))
                OtButton("Archive", onClick = onArchive, emphasis = OtEmphasis.Secondary, tooltip = "Ends the agent, keeps it in the archive")
                OtButton("Hide", onClick = onCloseTabs, emphasis = OtEmphasis.Primary, tooltip = "Enter")
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

private val DIALOG_WIDTH = 420.dp
