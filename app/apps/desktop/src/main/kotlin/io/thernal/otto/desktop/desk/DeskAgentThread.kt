package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.thread.DsThreadFold
import io.thernal.otto.core.designsystem.components.thread.ThreadPiece
import io.thernal.otto.core.designsystem.components.thread.foldTurns
import io.thernal.otto.core.designsystem.components.thread.rememberThreadFollow
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * An agent's transcript, newest at the bottom, with its point under it: the chat opens there, and goes back there
 * when the point changes. Each turn's tool calls and the words between them are folded into one line, the last answer
 * shown ([foldTurns]); a press opens a fold.
 */
@Composable
internal fun DeskAgentThread(
    agent: DeskAgentItem,
    chat: DeskAgentChat,
    point: DeskPoint?,
    onEarlier: () -> Unit,
    onKey: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val space = DsTheme.space
    val listState = rememberLazyListState()
    val pieces = remember(chat.lines) {
        chat.lines.foldTurns(
            isOwn = { line -> line.kind == DeskAgentLineKind.Owner },
            isAnswer = { line -> line.kind == DeskAgentLineKind.Agent },
            keyOf = DeskAgentLine::id,
        )
    }
    // The folds the owner opened, until another agent's chat is open.
    var opened by remember(agent.ref) { mutableStateOf(emptySet<String>()) }
    val newest = pieces.lastOrNull()
    val follow = rememberThreadFollow(
        listState = listState,
        newestKey = newest?.key,
        isNewestOwn = (newest as? ThreadPiece.Line)?.line?.kind == DeskAgentLineKind.Owner,
        lineCount = pieces.size,
        hasTail = point != null,
    )
    LaunchedEffect(point?.id, chat.isLoaded) {
        if (point != null) {
            listState.scrollToItem(0)
        }
    }
    Box(modifier = modifier.fillMaxWidth()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            reverseLayout = true,
            contentPadding = PaddingValues(space.space16),
            verticalArrangement = Arrangement.spacedBy(space.space16, Alignment.Bottom),
        ) {
            if (point != null) {
                item(key = POINT_KEY) {
                    DeskPointSay(point = point, onKey = onKey, isEnabled = !chat.isActing)
                }
            }
            pieces.asReversed().forEach { piece ->
                when (piece) {
                    is ThreadPiece.Line -> item(key = piece.key) {
                        SelectionContainer { DeskAgentLineView(piece.line) }
                    }
                    is ThreadPiece.Fold -> {
                        val isOpen = piece.key in opened
                        if (isOpen) {
                            items(piece.lines.asReversed(), key = DeskAgentLine::id) { line ->
                                SelectionContainer { DeskAgentLineView(line) }
                            }
                        }
                        item(key = piece.key) {
                            DsThreadFold(
                                summary = piece.lines.summary(),
                                isOpen = isOpen,
                                onToggle = { opened = if (isOpen) opened - piece.key else opened + piece.key },
                                toggleLabel = if (isOpen) "Fold the steps" else "Show the steps",
                                latest = piece.lines.lastOrNull()?.text?.lineSequence()?.firstOrNull { it.isNotBlank() },
                            )
                        }
                    }
                }
            }
            if (chat.before != null) {
                item(key = EARLIER_KEY) {
                    DsButton(
                        onClick = onEarlier,
                        emphasis = DsButtonEmphasis.quiet,
                        size = DsButtonSize.small,
                        isBusy = chat.isLoadingEarlier,
                    ) {
                        DsText(text = "Earlier messages")
                    }
                }
            }
        }
        if (chat.lines.isEmpty() && point == null) {
            DsText(
                text = when {
                    chat.problem != null -> "Could not read ${agent.name}'s chat — ${chat.problem}"
                    chat.isLoaded -> "No messages yet"
                    else -> "Reading its chat…"
                },
                modifier = Modifier.align(Alignment.Center).padding(space.space16),
                color = DsTheme.colors.content02,
            )
        }
        if (follow.unseen > 0) {
            DeskNewLinesKey(
                count = follow.unseen,
                onClick = follow::jump,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = space.space12),
            )
        }
    }
}

/** "12 steps", "1 step": a turn's tool calls and the words between them. */
private fun List<DeskAgentLine>.summary(): String = if (size == 1) "1 step" else "$size steps"

private const val POINT_KEY = "point"
private const val EARLIER_KEY = "earlier"
