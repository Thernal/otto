package io.thernal.otto.features.asks.impl.domain.repository

import io.thernal.otto.features.commands.api.domain.model.CommandOutcome

interface AgentRestartRepository {
    /** A failed agent's Start again, run on its computer. Throws when not sent. */
    suspend fun startAgain(
        macId: String,
        sessionId: String,
    ): CommandOutcome
}
