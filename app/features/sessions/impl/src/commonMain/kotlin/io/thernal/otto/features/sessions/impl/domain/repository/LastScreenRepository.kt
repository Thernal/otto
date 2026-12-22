package io.thernal.otto.features.sessions.impl.domain.repository

import io.thernal.otto.features.sessions.api.domain.model.AgentScreen

/** The agents' terminals as they were last seen, while the app runs: one opened again shows at once. */
interface LastScreenRepository {
    fun screen(sessionId: String): AgentScreen?

    fun keep(screen: AgentScreen)

    /** The cells a terminal last had on this phone, `(cols, rows)`: the next is asked for before it is laid out. */
    fun size(): Pair<Int, Int>?

    fun keepSize(
        cols: Int,
        rows: Int,
    )
}
