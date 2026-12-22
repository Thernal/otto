package io.thernal.otto.features.sessions.impl.presentation.view.closed.components

import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_earlier
import otto.features.sessions.impl.generated.resources.chat_retry
import otto.features.sessions.impl.generated.resources.closed_checked
import otto.features.sessions.impl.generated.resources.closed_failed
import otto.features.sessions.impl.generated.resources.closed_loading
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.say.DsSay
import io.thernal.otto.core.designsystem.components.say.DsSayCallbacks
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatMessageRow
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatMessageRowCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.chatPieces
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatPieces
import io.thernal.otto.features.sessions.impl.presentation.view.closed.contract.ClosedChatIntent
import io.thernal.otto.features.sessions.impl.presentation.view.closed.contract.ClosedChatState
import io.thernal.otto.features.sessions.impl.presentation.view.closed.model.ClosedChatHead
import org.jetbrains.compose.resources.stringResource

/** From the top, as it is read: what came of the agent, the way to older messages, then the messages. */
@Composable
internal fun ClosedChatThread(
    state: State<ClosedChatState>,
    onIntent: (ClosedChatIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chat = state.value
    val space = DsTheme.space
    val pieces = remember(chat.messages) { chat.messages.toChatPieces() }
    var opened by remember { mutableStateOf(emptySet<String>()) }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = space.gutter, vertical = space.space12),
        verticalArrangement = Arrangement.spacedBy(space.space16),
    ) {
        item(key = RESULT) { Result(head = chat.head) }
        val problem = chat.problem
        if (problem != null) {
            item(key = PROBLEM) {
                Line(
                    text = stringResource(Res.string.closed_failed, problem),
                    action = stringResource(Res.string.chat_retry),
                    onAction = { onIntent(ClosedChatIntent.Reload) },
                )
            }
        } else if (!chat.isLoaded) {
            item(key = PROBLEM) {
                DsText(
                    text = stringResource(Res.string.closed_loading),
                    style = DsTheme.typography.caption,
                    color = DsTheme.colors.content02,
                )
            }
        }
        if (chat.before != null) {
            item(key = EARLIER) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    DsButton(
                        onClick = { onIntent(ClosedChatIntent.LoadEarlier) },
                        emphasis = DsButtonEmphasis.quiet,
                        size = DsButtonSize.small,
                        enabled = !chat.isLoading,
                    ) {
                        DsText(text = stringResource(Res.string.chat_earlier))
                    }
                }
            }
        }
        chatPieces(
            pieces = pieces,
            opened = opened,
            onToggle = { key ->
                opened = if (key in opened) {
                    opened - key
                } else {
                    opened + key
                }
            },
            isReversed = false,
        ) { message ->
            ChatMessageRow(state = rememberUpdatedState(message), callbacks = ReadOnly)
        }
    }
}

@Composable
private fun Result(head: ClosedChatHead) {
    var isOpen by rememberSaveable { mutableStateOf(true) }
    val checked = head.checked?.let { stringResource(Res.string.closed_checked, it) }
    val details = listOfNotNull(checked, head.work.takeIf { it.isNotEmpty() })

    DsSay(
        title = head.result ?: head.name,
        isOpen = isOpen,
        callbacks = DsSayCallbacks(onToggle = { isOpen = !isOpen }),
        state = head.state,
        stateDescription = head.state.name,
        description = if (details.isEmpty()) {
            null
        } else {
            {
                SelectionContainer {
                    DsText(text = details.joinToString(separator = "\n"))
                }
            }
        },
    )
}

@Composable
private fun Line(
    text: String,
    action: String,
    onAction: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DsTheme.space.space8)) {
        DsText(text = text, style = DsTheme.typography.caption, color = DsTheme.colors.danger)
        DsButton(onClick = onAction, size = DsButtonSize.small) {
            DsText(text = action)
        }
    }
}

/** Nothing in a closed chat is sent again or read aloud. */
private val ReadOnly = ChatMessageRowCallbacks(onResend = {}, onEdit = {}, onRead = {}, onStopReading = {})

private const val RESULT = "result"
private const val PROBLEM = "problem"
private const val EARLIER = "earlier"
