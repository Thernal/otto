package io.thernal.otto.features.sessions.api.domain.model

/**
 * The marks the owner left on the agents that wait, by [LiveSession.key]: each holds the [LiveSession.waitsSince] it was
 * left at, so that an agent that finishes or asks again waits again.
 */
data class WaitingMarks(
    val marks: Map<WaitingMark, Map<String, Long>> = emptyMap(),
) {
    fun has(
        mark: WaitingMark,
        session: LiveSession,
    ): Boolean {
        val at = marks[mark]?.get(session.key) ?: return false
        return at >= session.waitsSince
    }
}
