package io.thernal.otto.features.auth.impl.data.mapper

import io.thernal.otto.core.protocol.PairingClaimDto
import io.thernal.otto.core.protocol.ProtocolJson
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.fail

/** The protocol's claims: the proof each carries is the one its code and its own fields make, as the daemon checks it. */
class PairingProofFixturesTest {
    private val fixtures = File(System.getProperty("protocol.fixtures") ?: fail("protocol.fixtures is not set"))

    @Test
    fun `a claim's proof is made of the code and the claim's own fields`() {
        for (name in listOf("android.json", "android-named.json")) {
            val json = fixtures.resolve("pairing-claim/$name").readText()
            val claim = ProtocolJson.decodeFromString(deserializer = PairingClaimDto.serializer(), string = json)

            assertEquals(claim.proof, claim.proofBy(code = CODE), name)
            assertNotEquals(claim.proof, claim.proofBy(code = "another"), name)
            assertNotEquals(claim.proof, claim.copy(publicKey = "another").proofBy(code = CODE), name)
        }
    }

    @Test
    fun `the pairing is kept under a name the code cannot be told from`() {
        assertEquals("9O0SGDOFltugERuVsCkRcQ", pairingNode(code = CODE))
    }

    private fun PairingClaimDto.proofBy(code: String): String {
        return pairingProof(code = code, userId = uid, deviceId = deviceId, publicKey = publicKey)
    }
}

/** The fixtures' code (`docs/protocol` → Pairing). */
private const val CODE = "k3Jd8sQ1vX0mB7pLw2ZtYg"
