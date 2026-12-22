package io.thernal.otto.features.sessions.impl.domain.repository

import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPermissionMode
import kotlinx.coroutines.flow.Flow

/** The permission mode the owner chose last, kept on the phone: the next new agent starts out with it. */
interface PermissionModeRepository {
    /** The last choice, then every change to it; [AgentStartPermissionMode.Default] before any. */
    fun permissionMode(): Flow<AgentStartPermissionMode>

    suspend fun setPermissionMode(mode: AgentStartPermissionMode)
}
