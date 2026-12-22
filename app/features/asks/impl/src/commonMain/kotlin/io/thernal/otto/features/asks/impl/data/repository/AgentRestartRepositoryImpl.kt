package io.thernal.otto.features.asks.impl.data.repository

import io.thernal.otto.features.asks.impl.domain.repository.AgentRestartRepository
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository

class AgentRestartRepositoryImpl(
    private val commandSharedRepository: CommandSharedRepository,
) : AgentRestartRepository {
    override suspend fun startAgain(
        macId: String,
        sessionId: String,
    ): CommandOutcome {
        return commandSharedRepository.run(
            macId = macId,
            name = CommandName.AgentAnswer,
            args = mapOf(SESSION_ID to sessionId, CHOICE to START_AGAIN),
        )
    }

    private companion object {
        const val SESSION_ID = "sessionId"
        const val CHOICE = "choice"

        /** The failure point's choice as the computer names it. */
        const val START_AGAIN = "Start again"
    }
}
