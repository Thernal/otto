package io.thernal.otto.features.auth.impl.domain.repository

import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.auth.impl.domain.model.Access
import io.thernal.otto.features.auth.impl.domain.model.PairingOutcome
import kotlinx.coroutines.flow.StateFlow

interface AuthRepository : AuthSharedRepository {
    fun access(): StateFlow<Access>

    /** Google through Firebase; `false` when the user closed the sheet. */
    suspend fun signIn(): Boolean

    override suspend fun signOut()

    /** A default name for this phone, two words that no computer or phone of the owner has. */
    suspend fun defaultDeviceName(): String

    /**
     * Claims the Mac's pairing [code] for this phone and waits for the daemon's decision; once paired, pins the Mac's
     * keys when their id is [kid] — the one the Mac's QR showed. Also while paired: pairing again pins a Mac's keys.
     * The phone is [name], which is [isNameChosen] when the owner typed it, else the default one made for it.
     */
    suspend fun pair(
        code: String,
        kid: String?,
        name: String,
        isNameChosen: Boolean,
    ): PairingOutcome

    /** The notifications step is behind the user, whether they allowed them or put it off. */
    suspend fun answerNotify()

    /**
     * Keeps `/devices/{deviceId}` in step while the phone is paired: every new push token goes there, and the
     * phone forgets the pairing once the Mac has removed the device. Never returns.
     */
    suspend fun syncDevice()
}
