package io.thernal.otto.features.commands.impl.data.mapper

import io.thernal.otto.core.protocol.CommandDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.core.protocol.toCanonicalJson
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class CanonicalJsonMapperTest {
    @Test
    fun `the signed text is sorted and tight and keeps empty args`() {
        val command = CommandDto(
            macId = "-mac",
            deviceId = "-device",
            name = "macStatus",
            issuedAt = 1_793_000_000_000L,
            expiresAt = 1_793_000_300_000L,
            signature = "c2ln",
        )

        assertEquals(
            """{"args":{},"deviceId":"-device","expiresAt":1793000300000,"issuedAt":1793000000000,""" +
                """"macId":"-mac","name":"macStatus"}""",
            command.toSignedText(),
        )
    }

    @Test
    fun `strings are escaped as RFC 8785 escapes them`() {
        val args = JsonObject(
            mapOf("text" to JsonPrimitive("a \"b\"\n\tc\u0001 ə/€"), "sessionId" to JsonPrimitive("s1")),
        )

        assertEquals("""{"sessionId":"s1","text":"a \"b\"\n\tc\u0001 ə/€"}""", args.toCanonicalJson())
    }

    @Test
    fun `the signed text of run-action holds the inputs nested with keys sorted at every level`() {
        val command = ProtocolJson.decodeFromString(deserializer = CommandDto.serializer(), string = RUN_ACTION)

        assertEquals(
            """{"args":{"actionId":"-OfT2a3b4c5d6e7f8g9h","digest":"$DIGEST","inputs":{"notes":"Fixes",""" +
                """"version":"2.4.0"}},"deviceId":"-OfQz3Ld9rT2kWm8bX1a","expiresAt":1793101900000,""" +
                """"issuedAt":1793101600000,"macId":"q7ZpX2mN4vB8kT1w","name":"runAction"}""",
            command.toSignedText(),
        )
    }

    @Test
    fun `nested objects in arrays are sorted too`() {
        val element = ProtocolJson.parseToJsonElement("""{"b":[{"z":1,"a":{"y":"1","x":"2"}}],"a":[]}""")

        assertEquals("""{"a":[],"b":[{"a":{"x":"2","y":"1"},"z":1}]}""", element.toCanonicalJson())
    }
}

private const val DIGEST = "6ba262b3e62cc5395cc104e84eb38954c365a5289d2c55d20038bfaccb6e0e0c"

private const val RUN_ACTION = """
{
  "macId": "q7ZpX2mN4vB8kT1w",
  "deviceId": "-OfQz3Ld9rT2kWm8bX1a",
  "name": "runAction",
  "args": {
    "actionId": "-OfT2a3b4c5d6e7f8g9h",
    "digest": "$DIGEST",
    "inputs": {
      "version": "2.4.0",
      "notes": "Fixes"
    }
  },
  "issuedAt": 1793101600000,
  "expiresAt": 1793101900000,
  "signature": "MEUCIQDexample-signature"
}
"""
