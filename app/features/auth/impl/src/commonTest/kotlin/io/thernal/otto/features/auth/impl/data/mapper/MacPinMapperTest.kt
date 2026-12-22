package io.thernal.otto.features.auth.impl.data.mapper

import io.thernal.otto.core.protocol.MacKeysDto
import io.thernal.otto.features.auth.impl.data.model.MacPinDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The protocol's test keys (`macs/home.json`), whose `kid` covers both keys and the fixtures' `macId`. */
class MacPinMapperTest {
    private val keys = MacKeysDto(kid = KID, seal = SEAL, sign = SIGN)

    @Test
    fun `keys whose id is the QR's are pinned`() {
        assertEquals(MacPinDto(kid = KID, seal = SEAL, sign = SIGN), keys.toMacPinDto(macId = MAC_ID, qrKid = KID))
    }

    @Test
    fun `another QR's id pins nothing`() {
        assertNull(keys.toMacPinDto(macId = MAC_ID, qrKid = "AAAAAAAAAAAAAAAAAAAAAA"))
    }

    @Test
    fun `keys swapped or moved to another Mac in Firebase pin nothing whatever kid the node claims`() {
        assertNull(keys.copy(seal = SIGN, sign = SEAL).toMacPinDto(macId = MAC_ID, qrKid = KID))
        assertNull(keys.toMacPinDto(macId = "another-mac-id00", qrKid = KID))
        assertNull(keys.copy(kid = "forged").toMacPinDto(macId = MAC_ID, qrKid = "forged"))
    }

    @Test
    fun `a key that is no uncompressed P-256 point pins nothing`() {
        assertNull(keys.copy(sign = "BF-Bupua").toMacPinDto(macId = MAC_ID, qrKid = KID))
        assertNull(keys.copy(sign = "not base64!").toMacPinDto(macId = MAC_ID, qrKid = KID))
    }
}

private const val MAC_ID = "q7ZpX2mN4vB8kT1w"
private const val KID = "UHT9krFuwzMbIf4SSs3gnQ"
private const val SEAL = "BOhJEnzxqgnhuGkwzJhLue_fh_7cHvgRT3L0lKqh7Ftaqvtr2IdfY1LzTwtpm2J5uH-bPKHOOmejjHFbZZp8gHY"
private const val SIGN = "BF-BupuaxqVEM6KCH-c9o1ifhEafc8Aajzt6yfeWlqwKrgdoJp26RJIAUCcTaDRDN_B38woGsB-J6eXfxelxF_8"
