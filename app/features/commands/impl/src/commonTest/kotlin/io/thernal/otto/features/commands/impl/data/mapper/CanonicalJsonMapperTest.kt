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
    fun `the signed text of ask-answer holds its answers as they are with the keys sorted`() {
        val command = ProtocolJson.decodeFromString(deserializer = CommandDto.serializer(), string = ASK_ANSWER)

        assertEquals(
            """{"args":{"answers":["Only the branch","dev, prod"],"askId":"-OfQz3Ld9rT2kWm8bX1a"},""" +
                """"deviceId":"-OfQz3Ld9rT2kWm8bX1a","expiresAt":1793000700000,"issuedAt":1793000400000,""" +
                """"macId":"q7ZpX2mN4vB8kT1w","name":"askAnswer"}""",
            command.toSignedText(),
        )
    }

    @Test
    fun `nested objects in arrays are sorted too`() {
        val element = ProtocolJson.parseToJsonElement("""{"b":[{"z":1,"a":{"y":"1","x":"2"}}],"a":[]}""")

        assertEquals("""{"a":[],"b":[{"a":{"x":"2","y":"1"},"z":1}]}""", element.toCanonicalJson())
    }
}

private const val ASK_ANSWER = """
{
  "macId": "q7ZpX2mN4vB8kT1w",
  "deviceId": "-OfQz3Ld9rT2kWm8bX1a",
  "name": "askAnswer",
  "args": {
    "askId": "-OfQz3Ld9rT2kWm8bX1a",
    "answers": [
      "Only the branch",
      "dev, prod"
    ]
  },
  "issuedAt": 1793000400000,
  "expiresAt": 1793000700000,
  "signature": "MEUCIQDexample-signature"
}
"""
