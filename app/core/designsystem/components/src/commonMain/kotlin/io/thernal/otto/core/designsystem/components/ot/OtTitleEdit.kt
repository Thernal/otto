package io.thernal.otto.core.designsystem.components.ot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme

/** A title being given another name where it stands: [onDone] with what was typed, [onCancel] when it stays as it was. */
@Immutable
data class OtRename(
    val onDone: (String) -> Unit,
    val onCancel: () -> Unit,
)

/**
 * A title as a field, in the title's own [style], all of it chosen so the first key replaces it: Enter or a click
 * elsewhere keeps what was typed, Esc gives the old name back.
 */
@Composable
internal fun OtTitleEdit(
    title: String,
    rename: OtRename,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val colors = OtTheme.colors
    var value by remember {
        mutableStateOf(
            TextFieldValue(text = title, selection = TextRange(start = 0, end = title.length)),
        )
    }
    var hasFocus by remember { mutableStateOf(false) }
    var isOver by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val end = { isKept: Boolean ->
        if (!isOver) {
            isOver = true
            if (isKept && value.text != title) {
                rename.onDone(value.text)
            } else {
                rename.onCancel()
            }
        }
    }
    BasicTextField(
        value = value,
        onValueChange = { typed -> value = typed },
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(colors.content01),
        modifier = modifier
            .background(color = colors.overlay08, shape = RoundedCornerShape(OtTheme.metrics.radiusXs))
            .padding(horizontal = OtSpace.s4)
            .focusRequester(focus)
            .onFocusChanged { state ->
                if (state.isFocused) {
                    hasFocus = true
                } else if (hasFocus) {
                    end(true)
                }
            }
            .onPreviewKeyEvent { event ->
                val isEnter = event.key == Key.Enter || event.key == Key.NumPadEnter
                val isEscape = event.key == Key.Escape
                if (event.type == KeyEventType.KeyDown && (isEnter || isEscape)) {
                    end(isEnter)
                }
                isEnter || isEscape
            },
    )
    LaunchedEffect(focus) { focus.requestFocus() }
}
