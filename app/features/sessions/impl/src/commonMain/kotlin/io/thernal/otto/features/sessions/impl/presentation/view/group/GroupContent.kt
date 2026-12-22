package io.thernal.otto.features.sessions.impl.presentation.view.group

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import io.thernal.otto.core.designsystem.components.clipboard.rememberDsPasteText
import io.thernal.otto.core.designsystem.components.ot.OtAppBar
import io.thernal.otto.core.designsystem.components.ot.OtIconButton
import io.thernal.otto.core.designsystem.components.ot.OtTab
import io.thernal.otto.core.designsystem.components.ot.OtTabs
import io.thernal.otto.core.designsystem.components.ot.otBottomRule
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.sessions.impl.presentation.view.group.components.GroupAnswers
import io.thernal.otto.features.sessions.impl.presentation.view.group.components.GroupInput
import io.thernal.otto.features.sessions.impl.presentation.view.group.components.GroupKeys
import io.thernal.otto.features.sessions.impl.presentation.view.group.components.GroupKeysState
import io.thernal.otto.features.sessions.impl.presentation.view.group.components.GroupScreen
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupIntent
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupState
import org.jetbrains.compose.resources.stringResource
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.group_new_agent

/**
 * The group's agents as tabs over the shown one's terminal, typed at directly: a tap brings the keyboard. Under it the
 * answers to what it asks and the keys a phone lacks.
 */
@Composable
internal fun GroupContent(
    state: State<GroupState>,
    onIntent: (GroupIntent) -> Unit,
    callbacks: GroupCallbacks,
    modifier: Modifier = Modifier,
) {
    val group = state.value
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val paste = rememberDsPasteText { text -> onIntent(GroupIntent.Paste(text = text)) }
    var isFocused by remember { mutableStateOf(false) }
    val isKeyboardUp = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val openKeyboard = {
        focus.requestFocus()
        keyboard?.show()
        Unit
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(OtTheme.colors.background01)
            .navigationBarsPadding()
            .imePadding(),
    ) {
        OtAppBar(title = group.title, onBack = callbacks.onBack) {
            OtIconButton(
                icon = Lucide.Plus,
                label = stringResource(Res.string.group_new_agent),
                onClick = callbacks.onNewAgent,
            )
        }
        OtTabs(
            tabs = group.tabs.map { tab -> OtTab(key = tab.sessionId, title = tab.title, state = tab.state) },
            selected = group.selected,
            onSelect = { sessionId -> onIntent(GroupIntent.Select(sessionId = sessionId)) },
            modifier = Modifier.fillMaxWidth().otBottomRule(OtTheme.colors.border01),
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            GroupInput(
                focusRequester = focus,
                onType = { text -> onIntent(GroupIntent.Type(text = text)) },
                onKey = { key -> onIntent(GroupIntent.Press(key = key)) },
                onFocus = { isFocused = it },
            )
            GroupScreen(
                group = group,
                isFocused = isFocused,
                onIntent = onIntent,
                onTap = openKeyboard,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (group.answers.isNotEmpty()) {
            GroupAnswers(answers = group.answers, onAnswer = { reply -> onIntent(GroupIntent.Answer(reply = reply)) })
        }
        GroupKeys(
            state = GroupKeysState(isCtrl = group.isCtrl, isAlt = group.isAlt, isKeyboardUp = isKeyboardUp),
            onIntent = onIntent,
            onPaste = paste,
            onSpeak = { group.selected?.let(callbacks.onChat) },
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
    GroupContent(
        state = rememberUpdatedState(GroupState(title = "Otto mac")),
        onIntent = {},
        callbacks = GroupCallbacks(onBack = {}, onChat = {}, onNewAgent = {}),
    )
}
