package io.thernal.otto.features.sessions.impl.presentation.view.group.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.designsystem.components.ot.terminal.OT_TERMINAL_TEXT
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalFrame
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalHistory
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalTyped
import io.thernal.otto.features.sessions.impl.presentation.view.group.attach.contract.GroupAttachState
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupReply
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupTab
import io.thernal.otto.features.sessions.impl.presentation.view.group.notes.contract.GroupNotesState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * The project's agents as tabs, the one [selected] shown, which works in [folder]; one without a terminal of Otto's
 * ([hasTerminal]) has its chat alone. The one shown: its terminal as its computer last drew it ([frame], none until
 * the first; [isStale] while it is an earlier look's; [isUnreached] when its computer does not answer), what was typed
 * to it and is not in the frame yet ([typed]), the lines over its screen ([history]), or that its computer alone can
 * scroll them ([isScrolledThere]), and the answers to what it asks ([askId]). [isCtrl] and [isAlt] are held for the next character; [attach] is a photo or a file
 * on its way into a terminal, [notes] the comments on what the agent said.
 */
@Immutable
data class GroupState(
    val title: String = "",
    val folder: String? = null,
    val hasTerminal: Boolean = true,
    val tabs: ImmutableList<GroupTab> = persistentListOf(),
    val selected: String? = null,
    val frame: OtTerminalFrame? = null,
    val isStale: Boolean = false,
    val isUnreached: Boolean = false,
    val typed: OtTerminalTyped = OtTerminalTyped(),
    val history: OtTerminalHistory? = null,
    val isScrolledThere: Boolean = false,
    val textSize: Float = OT_TERMINAL_TEXT,
    val isCtrl: Boolean = false,
    val isAlt: Boolean = false,
    val askId: String? = null,
    val answers: ImmutableList<GroupReply> = persistentListOf(),
    val isSending: Boolean = false,
    val attach: GroupAttachState = GroupAttachState(),
    val notes: GroupNotesState = GroupNotesState(),
) {
    /** The shown agent waits for an answer: what is typed there gives it. */
    val isAsking: Boolean
        get() = askId != null || tabs.any { tab -> tab.sessionId == selected && tab.state.isOwners }
}
