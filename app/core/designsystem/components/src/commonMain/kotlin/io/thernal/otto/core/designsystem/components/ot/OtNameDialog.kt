package io.thernal.otto.core.designsystem.components.ot

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.ot.OtType
import io.thernal.otto.core.designsystem.overlay.api.presentation.dialog.OverlayDialog

/** The words of an [OtNameDialog]: whose name it is, what an empty one gives back, and its two keys. */
data class OtNameWords(
    val title: String,
    val placeholder: String,
    val save: String,
    val cancel: String,
)

/** A name written over the page, [name] to begin with; the keyboard's own key saves it too. */
@Composable
fun OtNameDialog(
    name: String,
    words: OtNameWords,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable(name) { mutableStateOf(name) }
    val focus = remember { FocusRequester() }
    val save = {
        onDismiss()
        onSave(text.trim())
    }
    OverlayDialog(
        isVisible = true,
        onDismissRequest = onDismiss,
        modifier = Modifier.otDialogPlace(),
        style = otDialogStyle(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(OtSpace.s16),
            verticalArrangement = Arrangement.spacedBy(OtSpace.s16),
        ) {
            BasicText(
                text = words.title,
                style = OtTheme.type.read.copy(color = OtTheme.colors.content01, fontWeight = OtType.Semibold),
            )
            OtField(
                value = text,
                onValue = { next -> text = next },
                placeholder = words.placeholder,
                modifier = Modifier.fillMaxWidth(),
                focusRequester = focus,
                onEnter = save,
            )
            OtActions(
                actions = listOf(
                    OtAction(label = words.cancel, emphasis = OtEmphasis.Secondary, onClick = onDismiss),
                    OtAction(label = words.save, emphasis = OtEmphasis.Primary, onClick = save),
                ),
            )
        }
        LaunchedEffect(focus) { focus.requestFocus() }
    }
}
