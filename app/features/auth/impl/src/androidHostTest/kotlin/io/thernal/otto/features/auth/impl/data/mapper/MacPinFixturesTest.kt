package io.thernal.otto.features.auth.impl.data.mapper

import io.thernal.otto.core.protocol.MacDto
import io.thernal.otto.core.protocol.PairingDto
import io.thernal.otto.core.protocol.ProtocolJson
import kotlinx.serialization.DeserializationStrategy
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.fail

/** The protocol's Mac and pairing fixtures: the `kid` each carries is the one its keys and `macId` make. */
class MacPinFixturesTest {
    private val fixtures = File(System.getProperty("protocol.fixtures") ?: fail("protocol.fixtures is not set"))

    @Test
    fun `the kid of the Mac's keys in macs is the one its keys and macId make`() {
        val mac = fixtures.read(name = "macs/home.json", deserializer = MacDto.serializer())
        val keys = assertNotNull(mac.keys)

        val pin = assertNotNull(keys.toMacPinDto(macId = MAC_ID, qrKid = keys.kid))
        assertEquals(keys.kid, pin.kid)
        assertNull(keys.toMacPinDto(macId = "another-mac", qrKid = keys.kid))
    }

    @Test
    fun `the keys an open or a paired pairing carries pin for its macId`() {
        for (name in listOf("pairing/open.json", "pairing/paired.json")) {
            val pairing = fixtures.read(name = name, deserializer = PairingDto.serializer())
            val keys = assertNotNull(pairing.keys, name)

            val pin = assertNotNull(keys.toMacPinDto(macId = pairing.macId, qrKid = keys.kid), name)
            assertEquals(MAC_ID, pairing.macId, name)
            assertEquals(keys.sign, pin.sign, name)
        }
    }

    private fun <T> File.read(
        name: String,
        deserializer: DeserializationStrategy<T>,
    ): T {
        return ProtocolJson.decodeFromString(deserializer = deserializer, string = resolve(name).readText())
    }
}

private const val MAC_ID = "q7ZpX2mN4vB8kT1w"
