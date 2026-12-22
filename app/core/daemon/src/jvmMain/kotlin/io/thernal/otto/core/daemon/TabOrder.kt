package io.thernal.otto.core.daemon

/** What the daemon asks of the window for the tab of [sessionId] on the computer [macId]; [id] is answered. */
data class TabOrder(
    val id: Long,
    val action: Action,
    val macId: String,
    val sessionId: String,
) {
    enum class Action { Focus, Close }
}
