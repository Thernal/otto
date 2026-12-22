package io.thernal.otto.features.auth.impl.data.mapper

import io.thernal.otto.features.auth.impl.domain.model.PairingOutcome
import io.thernal.otto.core.protocol.PairingDto
import io.thernal.otto.core.protocol.PairingState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PairingMapperTest {
    private val open = PairingDto(
        macId = "q7ZpX2mN4vB8kT1w",
        createdAt = 1_793_000_000_000,
        expiresAt = 1_793_000_300_000,
    )

    @Test
    fun `an undecided pairing is no outcome yet`() {
        assertNull(open.toPairingOutcome())
    }

    @Test
    fun `the daemon's decision is the outcome`() {
        assertEquals(
            PairingOutcome.Paired(isKeyPinned = false),
            open.copy(state = PairingState.Paired).toPairingOutcome(),
        )
        assertEquals(
            PairingOutcome.Rejected(reason = "owned"),
            open.copy(state = PairingState.Rejected, reason = "owned").toPairingOutcome(),
        )
    }

    @Test
    fun `a pairing that is gone has expired`() {
        assertEquals(PairingOutcome.Expired, (null as PairingDto?).toPairingOutcome())
    }
}
