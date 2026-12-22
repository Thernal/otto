package io.thernal.otto.features.sessions.impl.presentation.view.chat.components

import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_earlier
import otto.features.sessions.impl.generated.resources.chat_empty_text
import otto.features.sessions.impl.generated.resources.chat_empty_title
import otto.features.sessions.impl.generated.resources.chat_failed_text
import otto.features.sessions.impl.generated.resources.chat_failed_title
import otto.features.sessions.impl.generated.resources.chat_retry
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.TriangleAlert
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.emptystate.DsEmptyState
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.tone.DsTone
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatPieces
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatDelivery
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatMessageItem
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatRole
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

/** [messages] the newest last; [pointKey] names the point said after them. */
internal data class ChatThreadState(
    val messages: ImmutableList<ChatMessageItem>,
    val hasEarlier: Boolean,
    val isLoadingEarlier: Boolean,
    val isLoaded: Boolean,
    val hasFailed: Boolean,
    val pointKey: String? = null,
)

/**
 * [onResend] and [onEdit] take a message sent from the phone that did not go, [onRead] one of Claude's to read aloud,
 * by its id.
 */
@Immutable
internal data class ChatThreadCallbacks(
    val onLoadEarlier: () -> Unit,
    val onReload: () -> Unit,
    val onResend: (String) -> Unit,
    val onEdit: (String) -> Unit,
    val onRead: (String) -> Unit,
    val onStopReading: () -> Unit,
)

/**
 * Laid out from the bottom: it opens on the newest message, and a new one comes in under the thumb. It follows a new
 * message while the newest is in view, and always the phone's own as it is sent. Each turn's tool calls and the words
 * between them are folded into one line under the owner's message, the last answer shown; a tap opens the fold.
 */
@Composable
internal fun ChatThread(
    state: State<ChatThreadState>,
    callbacks: ChatThreadCallbacks,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    point: (@Composable () -> Unit)? = null,
) {
    val thread = state.value
    val space = DsTheme.space
    val newest = thread.messages.lastOrNull()
    val pieces = remember(thread.messages) { thread.messages.toChatPieces() }
    // The folds opened, while the chat is open.
    var opened by remember { mutableStateOf(emptySet<String>()) }
    val rowCallbacks = ChatMessageRowCallbacks(
        onResend = callbacks.onResend,
        onEdit = callbacks.onEdit,
        onRead = callbacks.onRead,
        onStopReading = callbacks.onStopReading,
    )

    // Before the measure that brings the new message in: left alone, the list keeps the row it showed by its key,
    // which is now one above the newest.
    DisposableEffect(key1 = newest?.id) {
        if (listState.firstVisibleItemIndex == 0 || newest?.delivery == ChatDelivery.Sending) {
            listState.requestScrollToItem(index = 0)
        }
        onDispose {}
    }
    // A point that comes is brought into view the same way.
    DisposableEffect(key1 = thread.pointKey) {
        if (listState.firstVisibleItemIndex <= 1) {
            listState.requestScrollToItem(index = 0)
        }
        onDispose {}
    }

    when {
        thread.hasFailed && point == null -> DsEmptyState(
            icon = Lucide.TriangleAlert,
            title = stringResource(Res.string.chat_failed_title),
            text = stringResource(Res.string.chat_failed_text),
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = space.gutter, vertical = space.space12),
            tone = DsTone.Bad,
            actions = {
                DsButton(
                    onClick = callbacks.onReload,
                    emphasis = DsButtonEmphasis.secondary,
                    size = DsButtonSize.small,
                ) {
                    DsText(text = stringResource(Res.string.chat_retry))
                }
            },
        )

        thread.isLoaded && thread.messages.isEmpty() && point == null -> DsEmptyState(
            icon = Lucide.MessageSquare,
            title = stringResource(Res.string.chat_empty_title),
            text = stringResource(Res.string.chat_empty_text),
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = space.gutter, vertical = space.space12),
        )

        else -> LazyColumn(
            modifier = modifier,
            state = listState,
            contentPadding = PaddingValues(horizontal = space.gutter, vertical = space.space12),
            reverseLayout = true,
            verticalArrangement = Arrangement.spacedBy(space = space.space16, alignment = Alignment.Bottom),
        ) {
            if (point != null) {
                item(key = POINT, contentType = POINT) { point() }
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
                isReversed = true,
            ) { message ->
                ChatMessageRow(
                    state = rememberUpdatedState(message),
                    callbacks = rowCallbacks,
                )
            }
            if (thread.hasEarlier) {
                item(key = EARLIER, contentType = EARLIER) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        DsButton(
                            onClick = callbacks.onLoadEarlier,
                            emphasis = DsButtonEmphasis.quiet,
                            size = DsButtonSize.small,
                            enabled = !thread.isLoadingEarlier,
                        ) {
                            DsText(text = stringResource(Res.string.chat_earlier))
                        }
                    }
                }
            }
        }
    }
}

private const val EARLIER = "earlier"
private const val POINT = "point"

@DsPreview
@Composable
private fun Preview() {
    ChatThread(
        state = rememberUpdatedState(
            ChatThreadState(
                messages = persistentListOf(
                    ChatMessageItem(id = "u1", role = ChatRole.User, text = "Run the tests.", time = "11:42"),
                    ChatMessageItem(id = "a1", role = ChatRole.Assistant, text = "All passed.", time = "11:44"),
                ),
                hasEarlier = true,
                isLoadingEarlier = false,
                isLoaded = true,
                hasFailed = false,
            ),
        ),
        callbacks = ChatThreadCallbacks(
            onLoadEarlier = {},
            onReload = {},
            onResend = {},
            onEdit = {},
            onRead = {},
            onStopReading = {},
        ),
    )
}
