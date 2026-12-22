package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.desktop.settings.DeskSettings

/** Everything the window draws, from the board at one moment. */
data class DeskState(
    /** How many things wait for the owner: what the menu-bar icon counts. */
    val needsCount: Int = 0,
    val mac: DeskMac = DeskMac(isOnline = false, age = "", description = ""),
    val otto: DeskOtto = DeskOtto(
        state = DsState.Offline,
        description = "",
        canStop = false,
        line = "",
        age = "",
    ),
    /** The ids of the tasks that wait for an answer: their latest yes/no question in the chat carries the keys. */
    val waiting: Set<String> = emptySet(),
    /** Otto prepares an answer: the chat shows the dots. */
    val isOttoTyping: Boolean = false,
    /** A message is on its way to Otto. */
    val isSending: Boolean = false,
    /** Stop or Renew is waiting for the daemon. */
    val isStopping: Boolean = false,
    val isRenewing: Boolean = false,
    /** How the last press of the chat column ended. */
    val notice: DeskNotice? = null,
    /** This app's version; `null` when it does not run from a package. */
    val appVersion: String? = null,
    /** The agents by repo, who needs the owner, and the load. */
    val agents: DeskAgents = DeskAgents(),
    /** The owner's computers and phones, for Settings → Devices. */
    val devices: List<DeskDevice> = emptyList(),
    /** The owner's choices in Settings. */
    val settings: DeskSettings = DeskSettings(),
    /** The new agent being written. */
    val newAgent: DeskNewAgent = DeskNewAgent(),
    /** The open agent's chat. */
    val chat: DeskAgentChat = DeskAgentChat(),
    /** The archive's page. */
    val archive: DeskArchive = DeskArchive(),
    /** Offline: the values stand at the quiet alpha and nothing moves. */
    val isStale: Boolean = false,
)
