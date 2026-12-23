package io.thernal.otto.features.home.impl.data.repository

import io.thernal.otto.core.storage.testing.FakeKeyValueStore
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject

class NameRepositoryImplTest {
    private val ran = mutableListOf<Triple<String, CommandName, Map<String, String>>>()
    private val repository = NameRepositoryImpl(
        keyValueStore = FakeKeyValueStore(),
        commandSharedRepository = object : CommandSharedRepository {
            override suspend fun run(
                macId: String,
                name: CommandName,
                args: Map<String, String>,
            ): CommandOutcome {
                ran += Triple(macId, name, args)
                return CommandOutcome.Done(output = null)
            }

            override suspend fun runJson(
                macId: String,
                name: CommandName,
                args: JsonObject,
            ): CommandOutcome = error("not asked")
        },
    )

    @Test
    fun `a project keeps its name until it is given its own back`() = runTest {
        repository.nameProject(key = "mac|~/code/tool", name = "The  tool\n")
        repository.nameProject(key = "mac|~/code/other", name = "Other")
        assertEquals(
            mapOf("mac|~/code/tool" to "The tool", "mac|~/code/other" to "Other"),
            repository.projects().first(),
        )

        repository.nameProject(key = "mac|~/code/tool", name = " ")
        assertEquals(mapOf("mac|~/code/other" to "Other"), repository.projects().first())
    }

    @Test
    fun `an agent and a computer are named by their computer`() = runTest {
        repository.nameAgent(macId = "mac", sessionId = "a", name = "Search")
        repository.nameComputer(macId = "mac", name = "Desk")

        assertEquals(
            listOf(
                Triple("mac", CommandName.AgentRename, mapOf("sessionId" to "a", "name" to "Search")),
                Triple("mac", CommandName.DeviceRename, mapOf("name" to "Desk")),
            ),
            ran.toList(),
        )
    }
}
