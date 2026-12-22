package io.thernal.otto.desktop.desk

/** One agent: its computer and its session. */
data class DeskAgentRef(
    val macId: String,
    val sessionId: String,
) {
    /** The agent's key among the column's rows and folds. */
    val key: String get() = "$macId|$sessionId"
}
