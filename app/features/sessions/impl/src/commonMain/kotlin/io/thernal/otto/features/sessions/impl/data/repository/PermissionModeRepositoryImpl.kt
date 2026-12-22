package io.thernal.otto.features.sessions.impl.data.repository

import io.thernal.otto.core.storage.api.data.KeyValueStore
import io.thernal.otto.core.storage.api.data.stringKey
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPermissionMode
import io.thernal.otto.features.sessions.impl.domain.repository.PermissionModeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PermissionModeRepositoryImpl(
    private val keyValueStore: KeyValueStore,
) : PermissionModeRepository {
    override fun permissionMode(): Flow<AgentStartPermissionMode> {
        return keyValueStore.observe(Chosen).map { stored ->
            AgentStartPermissionMode.entries.firstOrNull { mode -> mode.name == stored }
                ?: AgentStartPermissionMode.Default
        }
    }

    override suspend fun setPermissionMode(mode: AgentStartPermissionMode) {
        keyValueStore.set(key = Chosen, value = mode.name)
    }
}

private val Chosen = stringKey("sessions_new_agent_permission_mode")
