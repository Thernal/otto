package io.thernal.otto.features.sessions.impl.presentation.view.group.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.designsystem.components.ot.terminal.OT_TERMINAL_TEXT
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalFrame
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalTyped
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupReply
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupTab
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * The group's agents as tabs, the one [selected] shown: its terminal as its computer last drew it ([frame], none until
 * the first; [isStale] while it is an earlier look's; [isUnreached] when its computer does not answer), what was typed
 * to it and is not in the frame yet ([typed]), and the answers to what it asks ([askId]). [isCtrl] and [isAlt] are held
 * for the next character.
 */
@Immutable
data class GroupState(
    val title: String = "",
    val tabs: ImmutableList<GroupTab> = persistentListOf(),
    val selected: String? = null,
    val frame: OtTerminalFrame? = null,
    val isStale: Boolean = false,
    val isUnreached: Boolean = false,
    val typed: OtTerminalTyped = OtTerminalTyped(),
    val textSize: Float = OT_TERMINAL_TEXT,
    val isCtrl: Boolean = false,
    val isAlt: Boolean = false,
    val askId: String? = null,
    val answers: ImmutableList<GroupReply> = persistentListOf(),
    val isSending: Boolean = false,
)
