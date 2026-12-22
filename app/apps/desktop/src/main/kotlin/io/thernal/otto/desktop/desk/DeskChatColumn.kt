package io.thernal.otto.desktop.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import io.thernal.otto.core.daemon.ChatReplyTo
import io.thernal.otto.core.designsystem.components.ask.DsAskKey
import io.thernal.otto.core.designsystem.components.bubble.DsBubble
import io.thernal.otto.core.designsystem.components.bubble.DsTypingDots
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.thread.rememberThreadFollow
import io.thernal.otto.core.designsystem.components.zone.DsZoneEmpty
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Otto's chat: the thread (newest at the bottom), the search and the composer. Files dropped on it, pasted with ⌘V or
 * picked with the clip go with the next message.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun DeskChatColumn(
    desk: DeskState,
    messages: List<DeskMessage>,
    problem: String?,
    isSearching: Boolean,
    actions: DeskActions,
    onCloseSearch: () -> Unit,
    ui: DeskUi,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var answering by remember { mutableStateOf<Pair<String, String>?>(null) }
    val space = DsTheme.space
    val colors = DsTheme.colors
    // Kept by the window, not the page: Otto's chat left for an agent's and opened again finds them as they were.
    var query by ui::ottoQuery
    val draft = ui.ottoDraft
    val files = ui.outgoing
    val composerFocus = remember { FocusRequester() }
    // ⌘L: the composer takes the focus once it is drawn, however the chat came to be shown.
    // A reply started: the field takes the focus, for the same message again too.
    LaunchedEffect(ui.replyStarts) {
        if (ui.replyStarts > 0) {
            composerFocus.requestFocus()
        }
    }
    LaunchedEffect(ui.isComposerFocusWanted) {
        if (ui.isComposerFocusWanted) {
            composerFocus.requestFocus()
            ui.isComposerFocusWanted = false
        }
    }
    val thread = remember(messages) { messages.forOtto() }
    val isTyping = !isSearching && desk.isOttoTyping
    val shown = if (isSearching && query.isNotBlank()) {
        thread.filter { it.text.contains(query.trim(), ignoreCase = true) }
    } else {
        thread
    }
    LaunchedEffect(isSearching) {
        if (!isSearching) {
            query = ""
        }
    }
    val result = if (isSearching && query.isNotBlank()) {
        if (shown.isEmpty()) "No match — try other words" else "${shown.size} of ${thread.size}"
    } else {
        null
    }
    var quoteNotice by remember { mutableStateOf<DeskNotice?>(null) }
    LaunchedEffect(quoteNotice) {
        if (quoteNotice != null) {
            delay(NOTICE_MS)
            quoteNotice = null
        }
    }
    var flashId by remember { mutableStateOf<String?>(null) }
    val notice = when {
        desk.isSending -> DeskNotice("Sending…", isError = false)
        else -> desk.notice ?: problem?.let { DeskNotice(it, isError = true) } ?: quoteNotice
    }
    val reply = ui.reply
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background01)
            .onPreviewKeyEvent { event ->
                // Esc cancels the reply being written.
                val isCancel = event.type == KeyEventType.KeyDown && event.key == Key.Escape && ui.reply != null
                if (isCancel) {
                    ui.cancelReply()
                }
                isCancel
            }
            .deskFileTarget(files = files, ui = ui),
    ) {
        if (isSearching) {
            DeskSearchField(
                query = query,
                result = result,
                onChange = { query = it },
                onClose = onCloseSearch,
                focusRequests = ui.searchRequests,
                modifier = Modifier.padding(horizontal = space.space16, vertical = space.space8),
            )
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (shown.isEmpty() && !isTyping) {
                val isMiss = isSearching && query.isNotBlank()
                DsZoneEmpty(
                    glyph = DsState.Idle,
                    text = if (isMiss) "No match" else "No messages yet",
                    caption = if (isMiss) "Try other words" else "Say hi, or ask what is running",
                )
            }
            val listState = rememberLazyListState()
            val newest = shown.lastOrNull()
            // A quote leads to its original: scrolled to and marked for a moment, or a notice that it is not here.
            val openQuoted: (String) -> Unit = { messageId ->
                val at = shown.asReversed().indexOfFirst { it.id == messageId }
                if (at < 0) {
                    quoteNotice = DeskNotice("The message is not in this chat", isError = false)
                } else {
                    scope.launch {
                        listState.animateScrollToItem(at + if (isTyping) 1 else 0)
                        flashId = messageId
                        delay(FLASH_HOLD_MS)
                        flashId = null
                    }
                }
            }
            val follow = rememberThreadFollow(
                listState = listState,
                newestKey = newest?.id,
                isNewestOwn = newest?.kind == DeskMessageKind.Owner,
                lineCount = shown.size,
                hasTail = isTyping,
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                reverseLayout = true,
                contentPadding = PaddingValues(space.space16),
                verticalArrangement = Arrangement.spacedBy(space.space16, Alignment.Bottom),
            ) {
                if (isTyping) {
                    item(key = TYPING_KEY) {
                        DsTypingDots(description = "Otto is typing")
                    }
                }
                items(shown.asReversed(), key = DeskMessage::id) { message ->
                    Message(
                        message = message,
                        isFlashing = flashId == message.id,
                        onReply = ui::startReply,
                        onOpenQuoted = openQuoted,
                        answering = answering,
                        onAnswer = { text ->
                            if (answering == null) {
                                answering = message.id to text
                                scope.launch {
                                    actions.onSend(text, message.taskId, null)
                                    answering = null
                                }
                            }
                        },
                    )
                }
            }
            if (ui.isDropping) {
                DeskDropHint(modifier = Modifier.matchParentSize())
            }
            if (follow.unseen > 0) {
                DeskNewLinesKey(
                    count = follow.unseen,
                    onClick = follow::jump,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = space.space12),
                )
            }
        }
        notice?.let {
            DeskNoticeLine(
                notice = it,
                onRetry = { retry ->
                    when (retry) {
                        DeskRetry.Send -> sendDraft(draft, actions, null, files, reply) { clearReply(ui, reply) }
                        DeskRetry.Stop -> actions.onStop()
                        DeskRetry.Renew -> actions.onRenew()
                        DeskRetry.None -> Unit
                    }
                },
                onDismiss = actions.onDismissNotice,
            )
        }
        if (reply != null) {
            DeskReplyChip(
                quote = reply,
                onClose = ui::cancelReply,
                modifier = Modifier.padding(start = space.space16, end = space.space16, top = space.space12),
            )
        }
        DeskComposer(
            draft = draft,
            files = files,
            placeholder = "Message Otto",
            onSend = { scope.launch { sendDraft(draft, actions, null, files, reply) { clearReply(ui, reply) } } },
            isSending = desk.isSending,
            focusRequester = composerFocus,
            modifier = Modifier.padding(start = space.space16, end = space.space16, top = space.space12, bottom = space.space16),
        )
    }
}

/** Sent, the reply is done: cleared unless the owner has started another meanwhile. */
private fun clearReply(ui: DeskUi, sent: ChatReplyTo?) {
    if (ui.reply == sent) {
        ui.cancelReply()
    }
}

@Composable
private fun Message(
    message: DeskMessage,
    isFlashing: Boolean,
    onReply: (ChatReplyTo) -> Unit,
    onOpenQuoted: (String) -> Unit,
    answering: Pair<String, String>?,
    onAnswer: (String) -> Unit,
) {
    DeskReplyArea(message = message, isFlashing = isFlashing, onReply = onReply) {
        MessageBody(message, onOpenQuoted, answering, onAnswer)
    }
}

@Composable
private fun MessageBody(
    message: DeskMessage,
    onOpenQuoted: (String) -> Unit,
    answering: Pair<String, String>?,
    onAnswer: (String) -> Unit,
) {
    when (message.kind) {
        DeskMessageKind.Owner -> Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(DsTheme.space.space6),
        ) {
            message.attachments.forEach { DeskAttachmentView(attachment = it) }
            val quote = message.replyTo
            if (quote != null) {
                DeskQuotedBubble(message, quote, onOpenQuoted)
            } else if (message.text.isNotBlank()) {
                DsBubble(text = message.text, time = message.time, isOwner = true, density = DsDensity.Desk)
            } else {
                DsText(text = message.time, style = DsTheme.typography.caption, color = DsTheme.colors.content02)
            }
        }
        DeskMessageKind.Otto -> Column(verticalArrangement = Arrangement.spacedBy(DsTheme.space.space6)) {
            message.file?.let { DeskFileCard(file = it, time = message.time) }
                ?: OttoBubble(message, answering, onAnswer)
        }
        DeskMessageKind.Event -> DsText(
            text = "${message.time}  ${message.text}",
            modifier = Modifier.fillMaxWidth(),
            style = DsTheme.typography.caption,
            color = DsTheme.colors.content02,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun OttoBubble(
    message: DeskMessage,
    answering: Pair<String, String>?,
    onAnswer: (String) -> Unit,
) {
    DsBubble(
        text = message.text,
        time = message.time,
        isMarkdown = true,
        dismiss = DsAskKey(
            label = "No",
            onClick = { onAnswer("No") },
            isBusy = answering == message.id to "No",
            isEnabled = answering == null,
        ).takeIf { message.isYesNo },
        go = DsAskKey(
            label = "Yes",
            onClick = { onAnswer("Yes") },
            isBusy = answering == message.id to "Yes",
            isEnabled = answering == null,
        ).takeIf { message.isYesNo },
        isChoice = false,
        density = DsDensity.Desk,
    )
}

private const val TYPING_KEY = "typing"
private const val NOTICE_MS = 3_000L
private const val FLASH_HOLD_MS = 250L
