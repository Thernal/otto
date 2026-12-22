package io.thernal.otto.features.sessions.api.domain.model

/**
 * An agent's pane as text with its colours (SGR sequences), while someone watches. [back]: how many lines further up than
 * its end.
 */
data class AgentScreen(
    val macId: String,
    val sessionId: String,
    val text: String,
    val cols: Int,
    val rows: Int,
    val at: Long,
    val cursor: AgentScreenCursor? = null,
    val back: Int = 0,
)
