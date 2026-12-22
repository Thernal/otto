package io.thernal.otto.features.sessions.impl.presentation.view.chat.agent.contract

import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatConfirm

/**
 * [isSubagentsShown]: the sheet of the agents it started is open; it stays so while one of them is open on top.
 * [screen] is a stuck agent's pane as it is now. [toggledPoint] is the point the owner folded or unfolded. [confirm]
 * is asked about, with the agents it started closing too when [isClosingChildren] and the folder's [gitStatus] once
 * its computer says; [isBusy] while it is done. [movingTo]: the account its work is on its way to.
 */
data class AgentState(
    val isInfoShown: Boolean = false,
    val isSubagentsShown: Boolean = false,
    val toggledPoint: String? = null,
    val screen: String? = null,
    val confirm: ChatConfirm? = null,
    val isClosingChildren: Boolean = false,
    val gitStatus: String? = null,
    val isBusy: Boolean = false,
    val movingTo: String? = null,
)
