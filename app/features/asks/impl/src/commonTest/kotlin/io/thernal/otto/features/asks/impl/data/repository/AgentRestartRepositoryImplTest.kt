package io.thernal.otto.features.asks.impl.data.repository

import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

class AgentRestartRepositoryImplTest {
    private val sent = mutableListOf<Triple<String, CommandName, Map<String, String>>>()
    private val agentRestartRepository = AgentRestartRepositoryImpl(
        commandSharedRepository = object : CommandSharedRepository {
            override suspend fun run(
                macId: String,
                name: CommandName,
                args: Map<String, String>,
            ): CommandOutcome {
                sent += Triple(macId, name, args)
                return CommandOutcome.Done(output = null)
            }

            override suspend fun runJson(
                macId: String,
                name: CommandName,
                args: JsonObject,
            ): CommandOutcome {
                error("not sent this way")
            }
        },
    )

    @Test
    fun `Start again answers the failed agent on its computer`() = runTest {
        val outcome = agentRestartRepository.startAgain(macId = "mac", sessionId = "session")

        assertEquals(CommandOutcome.Done(output = null), outcome)
        val args = mapOf("sessionId" to "session", "choice" to "Start again")
        assertEquals(listOf(Triple("mac", CommandName.AgentAnswer, args)), sent)
    }
}
