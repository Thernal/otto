package io.thernal.otto.features.sessions.impl.presentation.view.group.components

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.thernal.otto.features.sessions.impl.presentation.view.group.mapper.typedSince
import io.thernal.otto.features.sessions.impl.presentation.view.group.mapper.withHeld
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupKey

/**
 * The keyboard's way into the terminal: a field the owner never sees, whose every change goes as what was typed
 * ([onType]) and what was taken back (a Backspace each). It keeps one blank in it, so that Backspace on an empty line
 * reaches the terminal too; the keys a keyboard of its own has beyond text go as keys ([onKey]).
 */
@Composable
internal fun GroupInput(
    focusRequester: FocusRequester,
    onType: (String) -> Unit,
    onKey: (GroupKey) -> Unit,
    onFocus: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var value by remember { mutableStateOf(Blank) }
    BasicTextField(
        value = value,
        onValueChange = { changed ->
            val typed = changed.text.typedSince(value.text)
            if (typed.isNotEmpty()) {
                onType(typed)
            }
            // A word the keyboard still composes stays, so that it can correct it; anything else starts over.
            value = if (changed.composition != null && changed.text.startsWith(BLANK)) {
                changed
            } else {
                Blank
            }
        },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
        ),
        modifier = modifier
            .size(1.dp)
            .alpha(0f)
            .focusRequester(focusRequester)
            .onFocusChanged { state -> onFocus(state.isFocused) }
            .onPreviewKeyEvent { event ->
                val key = event.toGroupKey()
                val chord = event.toChord()
                key?.let(onKey)
                chord?.let(onType)
                key != null || chord != null
            },
    )
}

/** The key pressed on a keyboard of its own, when the field would not turn it into text. */
private fun KeyEvent.toGroupKey(): GroupKey? = when {
    type != KeyEventType.KeyDown -> null
    key == Key.Tab && isShiftPressed -> GroupKey.BackTab
    else -> Named[key]
}

/** Ctrl and a letter on a keyboard of its own, as a terminal sends it. */
private fun KeyEvent.toChord(): String? {
    if (type != KeyEventType.KeyDown || !isCtrlPressed) {
        return null
    }
    val letter = utf16CodePoint.takeIf { code -> code >= ' '.code }?.toChar()?.toString() ?: return null
    return letter.withHeld(isCtrl = true, isAlt = false).takeIf { sent -> sent != letter }
}

private const val BLANK = " "
private val Blank = TextFieldValue(text = BLANK, selection = TextRange(BLANK.length))

private val Named = mapOf(
    Key.Escape to GroupKey.Escape,
    Key.Tab to GroupKey.Tab,
    Key.DirectionUp to GroupKey.Up,
    Key.DirectionDown to GroupKey.Down,
    Key.DirectionLeft to GroupKey.Left,
    Key.DirectionRight to GroupKey.Right,
    Key.MoveHome to GroupKey.Home,
    Key.MoveEnd to GroupKey.End,
    Key.PageUp to GroupKey.PageUp,
    Key.PageDown to GroupKey.PageDown,
    Key.Delete to GroupKey.Delete,
)
