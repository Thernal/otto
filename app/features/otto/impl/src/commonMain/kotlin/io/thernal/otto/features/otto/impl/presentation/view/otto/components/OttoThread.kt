package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_typing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.bubble.DsTypingDots
import io.thernal.otto.core.designsystem.components.thread.rememberThreadFollow
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract.OttoFilesState
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFilePhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageDelivery
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageKind
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoSayKeyItem
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import org.jetbrains.compose.resources.stringResource

/**
 * [messages] the newest last; [hasEarlier] while the phone keeps older ones than these; [cards] by action id.
 * [files]: where each file a message hands the owner is. [isTyping] while Otto writes.
 * [sentSayKeys]: the messages whose keys take no more taps.
 */
internal data class OttoThreadState(
    val messages: ImmutableList<OttoMessageItem>,
    val hasEarlier: Boolean,
    val isLoaded: Boolean,
    val focusId: String?,
    val highlightId: String? = null,
    val cards: ImmutableMap<String, OttoActionItem> = persistentMapOf(),
    val files: OttoFilesState = OttoFilesState(),
    val isTyping: Boolean = false,
    val sentSayKeys: ImmutableSet<String> = persistentSetOf(),
)

@Immutable
internal data class OttoThreadCallbacks(
    val onNearTop: () -> Unit,
    val onResend: (String) -> Unit,
    val onFocused: () -> Unit,
    val onAction: (String) -> Unit,
    val onReply: (String, String) -> Unit,
    val onFile: (OttoFileItem) -> Unit,
    val onStartReply: (String, String?) -> Unit,
    val onOpenQuote: (String) -> Unit,
    val onSayKey: (String, OttoSayKeyItem) -> Unit,
    val onSayLink: (String) -> Unit,
)

/**
 * Laid out from the bottom: it opens on the newest message and follows a new one while the newest is in view, and
 * always the owner's own as it is sent; scrolled up to read, it stays, and a key says how many came and goes down to
 * them. The typing dots sit under the newest while Otto or the worker writes. The older messages are asked for while
 * [PREFETCH] rows are still above, so scrolling up never meets the end of what is loaded.
 */
@Composable
internal fun OttoThread(
    state: State<OttoThreadState>,
    callbacks: OttoThreadCallbacks,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    val thread = state.value
    val space = DsTheme.space
    val newest = thread.messages.lastOrNull()
    val onNearTop = rememberUpdatedState(callbacks.onNearTop)

    val follow = rememberThreadFollow(
        listState = listState,
        newestKey = newest?.id,
        isNewestOwn = newest?.delivery == OttoMessageDelivery.Sending,
        lineCount = thread.messages.size,
        hasTail = thread.isTyping,
    )
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val farthest = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && info.totalItemsCount - farthest <= PREFETCH
        }
            .distinctUntilChanged()
            .filter { isNear -> isNear }
            .collect { onNearTop.value() }
    }

    LaunchedEffect(thread.focusId, thread.messages) {
        val focusId = thread.focusId ?: return@LaunchedEffect
        val at = thread.messages.indexOfFirst { message -> message.id == focusId }
        if (at >= 0) {
            val tail = if (thread.isTyping) {
                1
            } else {
                0
            }
            listState.scrollToItem(index = thread.messages.lastIndex - at + tail)
            callbacks.onFocused()
        }
    }

    Box(modifier = modifier) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(horizontal = space.gutter, vertical = space.space12),
            reverseLayout = true,
            verticalArrangement = Arrangement.spacedBy(space = space.space12, alignment = Alignment.Bottom),
        ) {
            if (thread.isTyping) {
                item(key = TYPING_KEY, contentType = TYPING_KEY) {
                    DsTypingDots(
                        description = stringResource(Res.string.otto_typing),
                    )
                }
            }
            items(
                items = thread.messages.asReversed(),
                key = { message -> message.id },
                contentType = { message -> message.kind },
            ) { message ->
                OttoMessageRow(
                    state = rememberUpdatedState(message),
                    card = rememberUpdatedState(message.actionId?.let(thread.cards::get)),
                    filePhase = rememberUpdatedState(
                        message.file?.let { file -> thread.files.phaseOf(fileId = file.fileId) }
                            ?: OttoFilePhase.OnMac,
                    ),
                    callbacks = callbacks,
                    isHighlighted = message.id == thread.highlightId,
                    isSayKeySent = message.id in thread.sentSayKeys,
                )
            }
        }
        if (follow.unseen > 0) {
            OttoNewMessagesKey(
                count = follow.unseen,
                onClick = follow::jump,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = space.space12),
            )
        }
    }
}

/** Rows above the farthest one shown when the next, older messages are asked for. */
private const val PREFETCH = 60
private const val TYPING_KEY = "typing"

@DsPreview
@Composable
private fun Preview() {
    OttoThread(
        state = rememberUpdatedState(
            OttoThreadState(
                messages = persistentListOf(
                    OttoMessageItem(
                        id = "1",
                        kind = OttoMessageKind.Owner,
                        text = "Bu gün nə var?",
                        time = "09:12",
                        source = null,
                        delivery = null,
                    ),
                    OttoMessageItem(
                        id = "2",
                        kind = OttoMessageKind.Otto,
                        text = "Bu gün **3 iş** var.",
                        time = "09:12",
                        source = null,
                        delivery = null,
                    ),
                ),
                hasEarlier = false,
                isLoaded = true,
                focusId = null,
            ),
        ),
        callbacks = OttoThreadCallbacks(
            onNearTop = {},
            onResend = {},
            onFocused = {},
            onAction = {},
            onReply = { _, _ -> },
            onFile = {},
            onStartReply = { _, _ -> },
            onOpenQuote = {},
            onSayKey = { _, _ -> },
            onSayLink = {},
        ),
    )
}
