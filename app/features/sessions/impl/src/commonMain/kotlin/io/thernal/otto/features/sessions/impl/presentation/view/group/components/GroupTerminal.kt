package io.thernal.otto.features.sessions.impl.presentation.view.group.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import io.thernal.otto.core.designsystem.components.clipboard.rememberDsPasteText
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalScroll
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.otto.api.presentation.picker.LocalOttoPickers
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupIntent
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupState

/**
 * The shown session's terminal, typed at directly: a tap brings the keyboard. Under it the answers to what it asks and
 * the keys a phone lacks.
 */
@Composable
internal fun GroupTerminal(
    group: GroupState,
    onIntent: (GroupIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = remember(group.selected) { OtTerminalScroll() }
    // What is typed is seen: at the terminal's end.
    val onTyped = { intent: GroupIntent ->
        scroll.toEnd()
        onIntent(intent)
    }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val paste = rememberDsPasteText { text -> onTyped(GroupIntent.Paste(text = text)) }
    var isAttaching by remember { mutableStateOf(false) }
    val pickers = LocalOttoPickers.current
    val pickPhoto = pickers.rememberPhotoPicker { photo -> onIntent(GroupIntent.AttachPhoto(photo = photo)) }
    val pickFile = pickers.rememberFilePicker { file -> onIntent(GroupIntent.AttachFile(file = file)) }
    val closing = { pick: () -> Unit ->
        {
            isAttaching = false
            pick()
        }
    }
    var isFocused by remember { mutableStateOf(false) }
    val isKeyboardUp = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val openKeyboard = {
        focus.requestFocus()
        keyboard?.show()
        Unit
    }
    Column(modifier = modifier) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            GroupInput(
                focusRequester = focus,
                onType = { text -> onTyped(GroupIntent.Type(text = text)) },
                onKey = { key -> onTyped(GroupIntent.Press(key = key)) },
                onFocus = { isFocused = it },
            )
            GroupScreen(
                group = group,
                isFocused = isFocused,
                onIntent = onIntent,
                onTap = openKeyboard,
                scroll = scroll,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (group.answers.isNotEmpty()) {
            GroupAnswers(answers = group.answers, onAnswer = { reply -> onIntent(GroupIntent.Answer(reply = reply)) })
        }
        GroupAttachLine(attach = group.attach)
        if (isAttaching) {
            GroupAttachRow(onPhoto = pickPhoto?.let(closing), onFile = pickFile?.let(closing))
        }
        GroupKeys(
            state = GroupKeysState(
                isCtrl = group.isCtrl,
                isAlt = group.isAlt,
                isKeyboardUp = isKeyboardUp,
                isAttaching = isAttaching,
            ),
            onAttach = { isAttaching = !isAttaching }.takeIf { pickPhoto != null || pickFile != null },
            onIntent = { intent ->
                if (intent is GroupIntent.Press) {
                    onTyped(intent)
                } else {
                    onIntent(intent)
                }
            },
            onPaste = paste,
            onKeyboard = {
                if (isKeyboardUp) {
                    focusManager.clearFocus()
                } else {
                    openKeyboard()
                }
            },
        )
    }
}

@DsPreview
@Composable
private fun Preview() {
    GroupTerminal(group = GroupState(), onIntent = {})
}
