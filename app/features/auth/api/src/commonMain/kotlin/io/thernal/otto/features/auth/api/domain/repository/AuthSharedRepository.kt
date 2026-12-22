package io.thernal.otto.features.auth.api.domain.repository

import io.thernal.otto.features.auth.api.domain.model.MacPin
import kotlinx.coroutines.flow.Flow

interface AuthSharedRepository {
    /**
     * This phone's id in `/devices` while it is paired for the signed-in user, now and on every change; else `null`.
     */
    fun pairedDeviceId(): Flow<String?>

    /** [text] signed with this device's key — the one its pairing gave the Mac: ECDSA P-256, DER, base64. */
    suspend fun sign(text: String): String

    /** Signs this phone out; the auth guard takes it to the sign-in screen. */
    suspend fun signOut()

    /** The keys this phone pinned, by `macId`, now and on every change: only a pairing at the Mac writes one. */
    fun macPins(): Flow<Map<String, MacPin>>
}
