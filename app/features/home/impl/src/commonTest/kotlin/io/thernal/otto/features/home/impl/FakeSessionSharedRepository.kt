package io.thernal.otto.features.home.impl

import io.thernal.otto.features.sessions.api.domain.model.Account
import io.thernal.otto.features.sessions.api.domain.model.AccountLimits
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.api.domain.model.MachineEvent
import io.thernal.otto.features.sessions.api.domain.model.MachineLoad
import io.thernal.otto.features.sessions.api.domain.model.MachineResources
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

internal class FakeSessionSharedRepository : SessionSharedRepository {
    val sessions = MutableStateFlow(emptyList<LiveSession>())
    val macs = MutableStateFlow(emptyList<Mac>())
    val events = MutableStateFlow(emptyList<MachineEvent>())

    override fun sessions(): Flow<List<LiveSession>> {
        return sessions
    }

    override fun macs(): Flow<List<Mac>> {
        return macs
    }

    override fun accounts(): Flow<List<Account>> {
        return flowOf(emptyList())
    }

    override fun limits(): Flow<List<AccountLimits>> {
        return flowOf(emptyList())
    }

    override fun loads(): Flow<List<MachineLoad>> {
        return flowOf(emptyList())
    }

    override fun events(): Flow<List<MachineEvent>> {
        return events
    }

    override fun resources(): Flow<List<MachineResources>> {
        return flowOf(emptyList())
    }

    override suspend fun keepHistory(
        macId: String,
        sessionId: String,
    ) = Unit
}
