package io.thernal.otto.features.home.impl.data.repository

import io.thernal.otto.core.storage.api.data.KeyValueStore
import io.thernal.otto.core.storage.api.data.stringKey
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.home.impl.domain.repository.NameRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class NameRepositoryImpl(
    private val keyValueStore: KeyValueStore,
    private val commandSharedRepository: CommandSharedRepository,
) : NameRepository {
    override fun projects(): Flow<Map<String, String>> {
        return keyValueStore.observe(Projects).map { stored -> stored.toNames() }
    }

    override suspend fun nameProject(
        key: String,
        name: String,
    ) {
        // One line each: a name with a line feed or a tab would be read as two.
        val written = name.split(Regex("\\s+")).filter { word -> word.isNotEmpty() }.joinToString(separator = " ")
        val names = projects().first() - key
        val next = if (written.isEmpty()) {
            names
        } else {
            names + (key to written)
        }
        val lines = next.map { (known, given) -> known + BETWEEN + given }
        keyValueStore.set(key = Projects, value = lines.joinToString(separator = "\n"))
    }

    override suspend fun nameAgent(
        macId: String,
        sessionId: String,
        name: String,
    ) {
        run(macId = macId, name = CommandName.AgentRename, args = mapOf("sessionId" to sessionId, "name" to name))
    }

    override suspend fun nameComputer(
        macId: String,
        name: String,
    ) {
        run(macId = macId, name = CommandName.DeviceRename, args = mapOf("name" to name))
    }

    private suspend fun run(
        macId: String,
        name: CommandName,
        args: Map<String, String>,
    ) {
        val outcome = commandSharedRepository.run(macId = macId, name = name, args = args)
        check(outcome is CommandOutcome.Done) { "the computer did not take the name: $outcome" }
    }

    private fun String?.toNames(): Map<String, String> {
        return this?.lines().orEmpty()
            .map { line -> line.split(BETWEEN) }
            .filter { parts -> parts.size == 2 }
            .associate { (key, name) -> key to name }
    }
}

private val Projects = stringKey("home_project_names")
private const val BETWEEN = "\t"
