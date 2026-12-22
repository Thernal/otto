package io.thernal.otto.features.auth.impl.data.mapper

import io.thernal.otto.features.auth.impl.domain.model.PairingOutcome
import io.thernal.otto.core.protocol.PairingDto
import io.thernal.otto.core.protocol.PairingState

/**
 * The daemon's decision, `null` while it has not decided; a pairing that is gone has expired. Paired pins nothing yet:
 * the keys are checked against the QR after.
 */
internal fun PairingDto?.toPairingOutcome(): PairingOutcome? {
    if (this == null) {
        return PairingOutcome.Expired
    }
    return when (state) {
        PairingState.Paired -> PairingOutcome.Paired(isKeyPinned = false)
        PairingState.Rejected -> PairingOutcome.Rejected(reason = reason)
        null -> null
    }
}
