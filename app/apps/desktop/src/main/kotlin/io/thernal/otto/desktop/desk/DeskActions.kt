package io.thernal.otto.desktop.desk

import io.thernal.otto.core.daemon.ChatReplyTo
import io.thernal.otto.desktop.Outcome

/**
 * What the window asks of the app: every press and every word, one lambda per action. The ones that wait for the
 * daemon return how they ended, so a view can keep a draft or say what failed.
 */
data class DeskActions(
    /** The owner's words, as the answer to [replyTo] when it is given. */
    val onSend: suspend (text: String, taskId: String?, replyTo: ChatReplyTo?) -> Outcome = { _, _, _ -> Outcome.Done },
    /** A message with the files the owner put on it. */
    val onSendFiles: suspend (text: String, taskId: String?, files: List<DeskOutgoing>, replyTo: ChatReplyTo?) -> Outcome =
        { _, _, _, _ -> Outcome.Done },
    val onStop: suspend () -> Outcome = { Outcome.Done },
    val onRenew: suspend () -> Outcome = { Outcome.Done },
    val onDismissNotice: () -> Unit = {},
    val onPage: (DeskPage) -> Unit = {},
    /** An agreement between managers on Load: [topic] runs [on] a computer's id, or `own`; empty takes it back. */
    val onAgree: suspend (topic: String, on: String) -> Outcome = { _, _ -> Outcome.Done },
    /** What a new agent's chat asks for. */
    val newAgent: DeskNewAgentActions = DeskNewAgentActions(),
    /** What the archive asks for. */
    val archive: DeskArchiveActions = DeskArchiveActions(),
    /** What Settings changes. */
    val settings: DeskSettingsActions = DeskSettingsActions(),
    /** What an agent's chat asks for. */
    val agent: DeskAgentActions = DeskAgentActions(),
)
