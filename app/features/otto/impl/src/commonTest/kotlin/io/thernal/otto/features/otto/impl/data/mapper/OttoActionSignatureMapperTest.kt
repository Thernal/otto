package io.thernal.otto.features.otto.impl.data.mapper

import io.thernal.otto.core.protocol.ActionDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.features.auth.api.domain.model.MacPin
import io.thernal.otto.features.otto.impl.data.source.ottoSignatureVerifier
import io.thernal.otto.features.otto.impl.domain.model.OttoAction
import io.thernal.otto.features.otto.impl.domain.model.OttoActionArg
import io.thernal.otto.features.otto.impl.domain.model.OttoActionInput
import io.thernal.otto.features.otto.impl.domain.model.OttoActionInputKind
import io.thernal.otto.features.otto.impl.domain.model.OttoActionTrust
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * The docs' card with escapes in its text, signed by the fixtures' test keys, checked with this platform's own
 * verifier — the JCA on Android, Security.framework on iOS.
 */
class OttoActionSignatureMapperTest {
    private val verifier = ottoSignatureVerifier()
    private val pin = MacPin(kid = KID, seal = SEAL, sign = SIGN)
    private val card = ESCAPES.toCard()

    @Test
    fun `a card signed by the keys pinned for its Mac is verified`() {
        assertEquals(OttoActionTrust.Verified, card.trust)
    }

    @Test
    fun `the signed text is the card without what changes as it runs as RFC 8785 JSON`() {
        assertEquals(SIGNED_TEXT, card.toSignedText())
    }

    @Test
    fun `a card changed after the Mac signed it is forged`() {
        val changed = listOf(
            card.copy(title = "Say hi"),
            card.copy(purpose = card.purpose + " "),
            card.copy(mac = "Office"),
            card.copy(taskId = "-task"),
            card.copy(digest = "0".repeat(DIGEST_LENGTH)),
            card.copy(expiresAt = card.expiresAt + 1),
            card.copy(run = card.run.copy(cwd = "/")),
            card.copy(run = card.run.copy(args = listOf(OttoActionArg.Value(value = "bye")))),
            card.copy(inputs = listOf(input())),
        )

        for (forged in changed) {
            assertEquals(OttoActionTrust.Forged, forged.toTrust(pin = pin, verifier = verifier), forged.toString())
        }
    }

    @Test
    fun `a signature that is another card's or not the pinned key's or not one at all is forged`() {
        val signatures = listOf(OTHER_CARD_SIGNATURE, "AAAA", "not base64 at all", "")

        for (signature in signatures) {
            val trust = card.copy(signature = signature).toTrust(pin = pin, verifier = verifier)

            assertEquals(OttoActionTrust.Forged, trust, signature)
        }
        assertEquals(OttoActionTrust.Forged, card.toTrust(pin = pin.copy(sign = SEAL), verifier = verifier))
        assertEquals(OttoActionTrust.Forged, card.toTrust(pin = pin.copy(sign = "AAAA"), verifier = verifier))
    }

    @Test
    fun `a card of other keys or of a Mac with no pin or with no signature is not verified`() {
        assertEquals(OttoActionTrust.OtherKey, card.toTrust(pin = pin.copy(kid = OTHER_KID), verifier = verifier))
        assertEquals(OttoActionTrust.OtherKey, card.copy(kid = OTHER_KID).toTrust(pin = pin, verifier = verifier))
        assertEquals(OttoActionTrust.NoPin, card.toTrust(pin = null, verifier = verifier))
        assertEquals(OttoActionTrust.Unsigned, card.copy(kid = null).toTrust(pin = pin, verifier = verifier))
        assertEquals(OttoActionTrust.Unsigned, card.copy(signature = null).toTrust(pin = null, verifier = verifier))
    }

    private fun String.toCard(): OttoAction {
        val dto = ProtocolJson.decodeFromString(deserializer = ActionDto.serializer(), string = this)
        return assertNotNull(dto.toOttoActionEntity(id = "-escapes").toOttoAction(pin = pin, verifier = verifier))
    }

    private fun input(): OttoActionInput {
        return OttoActionInput(
            id = "name",
            label = "Name",
            kind = OttoActionInputKind.Text,
            placeholder = null,
            options = emptyList(),
        )
    }
}

private const val DIGEST_LENGTH = 64
private const val KID = "UHT9krFuwzMbIf4SSs3gnQ"
private const val OTHER_KID = "AAAAAAAAAAAAAAAAAAAAAA"
private const val SEAL = "BOhJEnzxqgnhuGkwzJhLue_fh_7cHvgRT3L0lKqh7Ftaqvtr2IdfY1LzTwtpm2J5uH-bPKHOOmejjHFbZZp8gHY"
private const val SIGN = "BF-BupuaxqVEM6KCH-c9o1ifhEafc8Aajzt6yfeWlqwKrgdoJp26RJIAUCcTaDRDN_B38woGsB-J6eXfxelxF_8"

/** `actions/open-script.json`'s signature: the same keys, another card. */
private const val OTHER_CARD_SIGNATURE =
    "MEQCIDklw6QYtEWpyKF8jbMj9dPqxbMzxZfUzlNAziFOPwxiAiACF6nvBqOl936bdOPOBU8DCUTDMdT5IkWFH5mFMT85UA=="

/** `actions/open-escapes.json` in the docs. */
private const val ESCAPES = """
{"macId":"q7ZpX2mN4vB8kT1w","mac":"MacBook Pro","title":"Say \"hi\" — «escapes»",
"purpose":"Text a signature covers as RFC 8785 writes it:\n\t- a \"quote\", a \\ backslash and a control character \u0001;\n\t- non-ASCII as it is: Azərbaycan, 🚀.",
"kind":"command","run":{"program":"/bin/echo","args":[{"value":"hi"}],"cwd":"~"},
"digest":"006de7f37059eca5e90abfc2abdf71bb65394a4d0693357e62433c9b3f6d1dc5","state":"open",
"createdAt":1793101700000,"expiresAt":1793103500000,"updatedAt":1793101700000,"kid":"UHT9krFuwzMbIf4SSs3gnQ",
"signature":"MEYCIQD6JIGqvBB8txsbk0U769ZhkV1HXJJB6bnmNqTZQvr37wIhANKnDqeLS7384UFs3OIY0IQIGvwqp7QJMSwKv4LC9E1Q"}
"""

private const val SIGNED_TEXT =
    """{"createdAt":1793101700000,"digest":"006de7f37059eca5e90abfc2abdf71bb65394a4d0693357e62433c9b3f6d1dc5",""" +
        """"expiresAt":1793103500000,"kid":"UHT9krFuwzMbIf4SSs3gnQ","kind":"command","mac":"MacBook Pro",""" +
        """"macId":"q7ZpX2mN4vB8kT1w","purpose":"Text a signature covers as RFC 8785 writes it:\n\t- a \"quote\", """ +
        """a \\ backslash and a control character \u0001;\n\t- non-ASCII as it is: Azərbaycan, 🚀.",""" +
        """"run":{"args":[{"value":"hi"}],"cwd":"~","program":"/bin/echo"},"title":"Say \"hi\" — «escapes»"}"""
