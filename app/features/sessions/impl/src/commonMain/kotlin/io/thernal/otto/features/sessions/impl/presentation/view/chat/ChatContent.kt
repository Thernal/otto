package io.thernal.otto.features.sessions.impl.presentation.view.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_info
import otto.features.sessions.impl.generated.resources.chat_moving
import otto.features.sessions.impl.generated.resources.chat_session_ended
import otto.features.sessions.impl.generated.resources.chat_worktree
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.CircleSlash
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.appbar.DsScrollRule
import io.thernal.otto.core.designsystem.components.page.DsPage
import io.thernal.otto.core.designsystem.components.whererow.DsWhereRow
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.sessions.impl.presentation.view.chat.agent.contract.AgentIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatBar
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatComposer
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatConfirmSheet
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatFoot
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatInfoSheet
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatPointChoices
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatPointSay
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatSlashMenu
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatSubagentsSheet
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatThread
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatAttached
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatBarCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatBarState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatComposerCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatComposerState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatConfirmSheetCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatConfirmSheetState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatDraft
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatEnded
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatMovingTo
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatInfoSheetCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatInfoSheetState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatPointChoicesCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatPointChoicesState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatPointSayCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatPointSayState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatSlashMenu
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatSubagentsSheetCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatSubagentsSheetState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatThreadCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatThreadState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatWhere
import io.thernal.otto.features.sessions.impl.presentation.view.chat.preview.ChatStatePreviewProvider
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ChatContent(
    state: State<ChatState>,
    onIntent: (ChatIntent) -> Unit,
    callbacks: ChatCallbacks,
    modifier: Modifier = Modifier,
) {
    DsPage(modifier = modifier) {
        val listState = rememberLazyListState()
        // Laid out from the bottom: older messages are up under the bar while the list can still go forward.
        val isScrolled by remember(listState) { derivedStateOf { listState.canScrollForward } }
        val where = state.toChatWhere()
        val point = state.toChatPointSayState()
        val pointCallbacks = onIntent.toChatPointSayCallbacks()
        val isEnded = state.toChatEnded()
        val movingTo = state.toChatMovingTo()
        val hasPoint by remember(point) { derivedStateOf { point.value != null } }
        Column(modifier = Modifier.fillMaxSize()) {
            ChatBar(
                state = state.toChatBarState(),
                callbacks = onIntent.toChatBarCallbacks(
                    onBack = callbacks.onBack,
                    onNewAgent = { callbacks.onNewAgent(where.value?.first) },
                ),
            )
            where.value?.let { (path, isWorktree, computer) ->
                DsWhereRow(
                    path = path,
                    label = stringResource(Res.string.chat_info, path),
                    onClick = { onIntent(ChatIntent.Agent(AgentIntent.ShowInfo)) },
                    worktreeDescription = if (isWorktree) {
                        stringResource(Res.string.chat_worktree)
                    } else {
                        null
                    },
                    host = computer,
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                ChatThread(
                    state = state.toChatThreadState(),
                    callbacks = onIntent.toChatThreadCallbacks(),
                    modifier = Modifier.fillMaxSize(),
                    listState = listState,
                    point = if (hasPoint) {
                        { point.value?.let { said -> ChatPointSay(state = said, callbacks = pointCallbacks) } }
                    } else {
                        null
                    },
                )
                DsScrollRule(isShown = isScrolled, modifier = Modifier.align(Alignment.TopCenter))
            }
            val account = movingTo.value
            if (account != null) {
                ChatFoot(
                    icon = Lucide.ArrowRight,
                    text = stringResource(Res.string.chat_moving, account),
                    modifier = Modifier.navigationBarsPadding(),
                )
            } else if (isEnded.value) {
                ChatFoot(
                    icon = Lucide.CircleSlash,
                    text = stringResource(Res.string.chat_session_ended),
                    modifier = Modifier.navigationBarsPadding(),
                )
            } else {
                ChatPointChoices(
                    state = state.toChatPointChoicesState(),
                    callbacks = onIntent.toChatPointChoicesCallbacks(),
                )
                ChatSlashMenu(
                    items = state.toChatSlashMenu(),
                    onSelect = { name -> onIntent(ChatIntent.Slash(name)) },
                )
                ChatComposer(
                    state = state.toChatComposerState(),
                    draft = state.toChatDraft(),
                    callbacks = onIntent.toChatComposerCallbacks(),
                    modifier = Modifier
                        .imePadding()
                        .navigationBarsPadding(),
                    attached = state.toChatAttached(),
                )
            }
        }
        ChatInfoSheet(
            state = state.toChatInfoSheetState(),
            callbacks = onIntent.toChatInfoSheetCallbacks(onParent = callbacks.onParent),
        )
        ChatSubagentsSheet(
            state = state.toChatSubagentsSheetState(),
            callbacks = onIntent.toChatSubagentsSheetCallbacks(onSubagent = callbacks.onParent),
        )
        ChatConfirmSheet(
            state = state.toChatConfirmSheetState(),
            callbacks = onIntent.toChatConfirmSheetCallbacks(),
        )
    }
}

@DsPreview
@Composable
private fun Preview(@PreviewParameter(ChatStatePreviewProvider::class) state: ChatState) {
    ChatContent(
        state = rememberUpdatedState(state),
        onIntent = {},
        callbacks = ChatCallbacks(onBack = {}, onParent = {}, onNewAgent = {}),
    )
}
