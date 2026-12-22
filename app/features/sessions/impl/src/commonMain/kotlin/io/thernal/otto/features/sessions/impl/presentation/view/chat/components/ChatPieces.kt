package io.thernal.otto.features.sessions.impl.presentation.view.chat.components

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_steps
import otto.features.sessions.impl.generated.resources.chat_steps_fold
import otto.features.sessions.impl.generated.resources.chat_steps_show
import io.thernal.otto.core.designsystem.components.thread.DsThreadFold
import io.thernal.otto.core.designsystem.components.thread.ThreadPiece
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatMessageItem
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * [pieces] as list items, the newest first when [isReversed] (a list laid out from the bottom): a line as [row] draws
 * it, a fold as one line that [onToggle] opens to its messages while its key is in [opened]. The fold's line stays
 * above its messages on the screen, whichever way the list is laid out.
 */
internal fun LazyListScope.chatPieces(
    pieces: List<ThreadPiece<ChatMessageItem>>,
    opened: Set<String>,
    onToggle: (String) -> Unit,
    isReversed: Boolean,
    row: @Composable (ChatMessageItem) -> Unit,
) {
    pieces.inOrder(isReversed).forEach { piece ->
        when (piece) {
            is ThreadPiece.Line -> item(key = piece.key, contentType = MESSAGE) { row(piece.line) }

            is ThreadPiece.Fold -> {
                val isOpen = piece.key in opened
                val messages = piece.lines.takeIf { isOpen }.orEmpty().inOrder(isReversed)
                val head = { foldLine(fold = piece, isOpen = isOpen, onToggle = onToggle) }
                if (!isReversed) {
                    head()
                }
                items(items = messages, key = { message -> message.id }, contentType = { MESSAGE }) { message ->
                    row(message)
                }
                if (isReversed) {
                    head()
                }
            }
        }
    }
}

private fun LazyListScope.foldLine(
    fold: ThreadPiece.Fold<ChatMessageItem>,
    isOpen: Boolean,
    onToggle: (String) -> Unit,
) {
    item(key = fold.key, contentType = FOLD) {
        val count = fold.lines.size
        DsThreadFold(
            summary = pluralStringResource(Res.plurals.chat_steps, count, count),
            isOpen = isOpen,
            onToggle = { onToggle(fold.key) },
            toggleLabel = stringResource(
                if (isOpen) {
                    Res.string.chat_steps_fold
                } else {
                    Res.string.chat_steps_show
                },
            ),
            latest = fold.lines.lastOrNull()?.text?.lineSequence()?.firstOrNull { line -> line.isNotBlank() },
        )
    }
}

private fun <T> List<T>.inOrder(isReversed: Boolean): List<T> {
    return if (isReversed) {
        asReversed()
    } else {
        this
    }
}

private const val MESSAGE = "message"
private const val FOLD = "fold"
