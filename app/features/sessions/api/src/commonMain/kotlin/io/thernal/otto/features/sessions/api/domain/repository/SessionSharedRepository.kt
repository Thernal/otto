package io.thernal.otto.features.sessions.api.domain.repository

import io.thernal.otto.features.sessions.api.domain.model.Account
import io.thernal.otto.features.sessions.api.domain.model.AccountLimits
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.MachineEvent
import io.thernal.otto.features.sessions.api.domain.model.MachineLoad
import io.thernal.otto.features.sessions.api.domain.model.MachineResources
import io.thernal.otto.features.sessions.api.domain.model.Mac
import kotlinx.coroutines.flow.Flow

/** What the Macs report, now and on every change; empty while the phone may not read it. */
interface SessionSharedRepository {
    /** Every Mac's sessions, the latest change first. */
    fun sessions(): Flow<List<LiveSession>>

    fun macs(): Flow<List<Mac>>

    /** The accounts of every Mac, by their place: one account on two Macs is one, by its first alias. */
    fun accounts(): Flow<List<Account>>

    fun limits(): Flow<List<AccountLimits>>

    /** What each computer's agents hold of its budget; none from a daemon older than the manager. */
    fun loads(): Flow<List<MachineLoad>>

    /** The latest thing Otto finished in the background, per computer. */
    fun events(): Flow<List<MachineEvent>>

    /** What each Mac lends: its devices and build slot, by Mac id. */
    fun resources(): Flow<List<MachineResources>>

    /**
     * Reads what the session wrote since this phone last read it and keeps it on the phone, so its chat opens with it:
     * on a push about the session. Fails as a command does.
     */
    suspend fun keepHistory(
        macId: String,
        sessionId: String,
    )
}
