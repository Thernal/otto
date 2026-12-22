package io.thernal.otto.desktop.desk

import androidx.compose.runtime.MutableState
import io.thernal.otto.core.daemon.ChatReplyTo
import io.thernal.otto.desktop.Outcome

/**
 * Sends the draft with the [files] put on it, to Otto about [taskId] when it has one; both are kept until the daemon
 * has taken them, and cleared then — the draft only if it was not typed over meanwhile, the files sent only. [replyTo]
 * is the message they answer; [onSent] runs once the daemon has taken it.
 */
internal suspend fun sendDraft(
    draft: MutableState<String>,
    actions: DeskActions,
    taskId: String? = null,
    files: MutableList<DeskOutgoing>? = null,
    replyTo: ChatReplyTo? = null,
    onSent: () -> Unit = {},
) {
    val text = draft.value
    val sending = files?.toList().orEmpty()
    val outcome = if (sending.isEmpty()) actions.onSend(text, taskId, replyTo) else actions.onSendFiles(text, taskId, sending, replyTo)
    if (outcome is Outcome.Done) {
        if (draft.value == text) {
            draft.value = ""
        }
        files?.removeAll(sending)
        onSent()
    }
}
