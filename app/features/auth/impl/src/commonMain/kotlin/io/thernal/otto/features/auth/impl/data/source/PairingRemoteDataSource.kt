package io.thernal.otto.features.auth.impl.data.source

import io.thernal.otto.features.auth.impl.data.model.PairingClaimRequestDto
import io.thernal.otto.core.protocol.PairingDto
import kotlinx.coroutines.flow.Flow

interface PairingRemoteDataSource {
    fun newDeviceId(): String

    /** The names of the owner's computers and phones, for a default name to avoid; empty when the rules refuse the read. */
    suspend fun takenNames(): List<String>

    suspend fun claim(
        node: String,
        claim: PairingClaimRequestDto,
    )

    /** `/pairing/{node}`, readable once this phone has claimed it; `null` when it is gone. */
    fun pairing(node: String): Flow<PairingDto?>
}
