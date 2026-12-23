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
 * ([onType]) and what was taken back (a Backspace each); the keys a keyboard of its own has beyond text go as keys
 * ([onKey]).
 *
 * What was typed stays in it. A field given another text than its keyboard wrote starts that keyboard over: letters
 * typed meanwhile are lost and a Backspace held down stops. So it is emptied only now and then ([afterTyping]), and it
 * begins with a filler, for Backspace to have something to take when the terminal's line is older than the field's.
 */
@Composable
internal fun GroupInput(
    focusRequester: FocusRequester,
    onType: (String) -> Unit,
    onKey: (GroupKey) -> Unit,
    onFocus: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var value by remember { mutableStateOf(EmptyField) }
    BasicTextField(
        value = value,
        onValueChange = { changed ->
            val typed = changed.text.typedSince(value.text)
            if (typed.isNotEmpty()) {
                onType(typed)
            }
            value = changed.afterTyping(typed = typed)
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

/**
 * The field after [typed] came of it: as its keyboard left it, or empty again after an Enter, with the filler almost
 * used up, or grown long. The cursor stays at the end, where the terminal's is.
 */
internal fun TextFieldValue.afterTyping(typed: String): TextFieldValue {
    return when {
        '\n' in typed || text.length !in FIELD_LEAST..FIELD_MOST -> EmptyField
        selection.max != text.length -> copy(selection = TextRange(text.length))
        else -> this
    }
}

/** Short words, since a held Backspace takes whole ones after a while; a new line, so that what is typed begins one. */
private val Filler = "aaaa ".repeat(FILLER_WORDS).trimEnd() + "\n"
internal val EmptyField = TextFieldValue(text = Filler, selection = TextRange(Filler.length))
private const val FILLER_WORDS = 40
private const val FIELD_LEAST = 10
private const val FIELD_MOST = 1000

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
