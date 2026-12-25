package io.thernal.otto.features.sessions.impl.presentation.view.group.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview

/** A text written over the terminal, in its own face. [isTakingFocus]: the keyboard comes with it. */
@Composable
internal fun GroupNoteField(
    text: String,
    placeholder: String,
    onType: (String) -> Unit,
    modifier: Modifier = Modifier,
    isTakingFocus: Boolean = false,
) {
    // As the field keeps it itself, but for where the cursor starts: after what is there already.
    var value by remember { mutableStateOf(TextFieldValue(text = text, selection = TextRange(text.length))) }
    val focus = remember { FocusRequester() }
    val style = noteStyle()
    // Sent and emptied from outside.
    LaunchedEffect(text) {
        if (text.isEmpty() && value.text.isNotEmpty()) {
            value = TextFieldValue()
        }
    }
    LaunchedEffect(Unit) {
        if (isTakingFocus) {
            focus.requestFocus()
        }
    }
    Box(modifier = modifier) {
        if (value.text.isEmpty()) {
            BasicText(text = placeholder, style = style.copy(color = OtTheme.colors.content05), maxLines = 1)
        }
        BasicTextField(
            value = value,
            onValueChange = { next ->
                value = next
                onType(next.text)
            },
            textStyle = style,
            cursorBrush = SolidColor(style.color),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = FIELD_MOST)
                .verticalScroll(rememberScrollState())
                .focusRequester(focus)
                .semantics { contentDescription = placeholder },
        )
    }
}

private val FIELD_MOST = 132.dp

@DsPreview
@Composable
private fun Preview() {
    GroupNoteField(text = "Write both for two.", placeholder = "Your comment", onType = {})
}
