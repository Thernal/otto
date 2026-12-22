package io.thernal.otto.features.otto.impl.data.mapper

import io.thernal.otto.core.protocol.ActionDto
import io.thernal.otto.core.protocol.MacDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.features.auth.api.domain.model.MacPin
import io.thernal.otto.features.otto.impl.data.source.ottoSignatureVerifier
import io.thernal.otto.features.otto.impl.domain.model.OttoAction
import io.thernal.otto.features.otto.impl.domain.model.OttoActionBlock
import io.thernal.otto.features.otto.impl.domain.model.OttoActionTrust
import io.thernal.otto.features.otto.impl.domain.model.blockAt
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The protocol's action fixtures (the `actions` folder), kept as the phone keeps a card: its own digest is the one the
 * Mac wrote, and a signed one verifies with the keys `macs/home.json` holds — the docs' test keys.
 */
class OttoActionFixturesTest {
    private val fixtures = File(System.getProperty("protocol.fixtures") ?: fail("protocol.fixtures is not set"))
    private val files = fixtures
        .resolve("actions")
        .listFiles()
        .orEmpty()
        .sortedBy(File::getName)
    private val verifier = ottoSignatureVerifier()
    private val pin = fixtures.resolve("macs/home.json").readText()
        .let { json -> ProtocolJson.decodeFromString(deserializer = MacDto.serializer(), string = json) }
        .keys
        .let { keys -> assertNotNull(keys, "macs/home.json has no keys") }
        .let { keys -> MacPin(kid = keys.kid, seal = keys.seal, sign = keys.sign) }

    @Test
    fun `the digest of every action fixture is the one it carries`() {
        assertTrue(files.size >= FIXTURES, "the action fixtures are missing: ${files.map(File::getName)}")
        for (file in files) {
            val card = file.keptCard()

            assertEquals(card.digest, card.computedDigest, file.name)
        }
    }

    @Test
    fun `a fixture changed in one argument or in its script has another digest`() {
        for (file in files) {
            val dto = ProtocolJson.decodeFromString(deserializer = ActionDto.serializer(), string = file.readText())
            val kept = file.keptCard()
            val args = kept.run.args
            val changed = if (args.isEmpty()) {
                val script = assertNotNull(kept.run.script, file.name)
                kept.copy(run = kept.run.copy(script = script.copy(text = script.text + "rm -rf ~\n")))
            } else {
                kept.copy(run = kept.run.copy(args = args + args.last()))
            }

            assertEquals(dto.digest, kept.toDigest(), file.name)
            assertTrue(changed.toDigest() != dto.digest, file.name)
        }
    }

    @Test
    fun `an open fixture that has not run out of time can be run and a changed one cannot`() {
        val open = File(files.first().parentFile, "open-script.json").keptCard()
        val changed = open.copy(run = open.run.copy(cwd = "~/Documents"))

        assertEquals(null, open.blockAt(now = open.createdAt))
        val shown = changed.copy(computedDigest = changed.toDigest())

        assertEquals(OttoActionBlock.DigestMismatch, shown.blockAt(now = 0L))
    }

    @Test
    fun `every signed fixture verifies with the pinned keys of its Mac and the others are unsigned`() {
        val trust = files.associate { file -> file.name to file.keptCard().trust }

        val signed = trust.filterValues { value -> value == OttoActionTrust.Verified }.keys
        assertEquals(SIGNED, signed, trust.toString())
        val unsigned = trust.filterKeys { name -> name !in SIGNED }.values
        assertTrue(unsigned.all { value -> value == OttoActionTrust.Unsigned }, trust.toString())
    }

    @Test
    fun `a signed fixture changed in its title, its purpose or what it runs is forged`() {
        for (name in SIGNED) {
            val card = File(files.first().parentFile, name).keptCard()
            val changed = listOf(
                card.copy(title = card.title + "!"),
                card.copy(purpose = card.purpose.replaceFirstChar { first -> first.lowercaseChar() }),
                card.copy(run = card.run.copy(program = "/bin/rm")),
                card.copy(run = card.run.copy(cwd = "~/Documents")),
            )

            for (forged in changed) {
                assertEquals(OttoActionTrust.Forged, forged.toTrust(pin = pin, verifier = verifier), name)
            }
            assertEquals(OttoActionTrust.OtherKey, card.toTrust(pin = pin.copy(kid = "other"), verifier = verifier))
        }
    }

    private fun File.keptCard(): OttoAction {
        val dto = ProtocolJson.decodeFromString(deserializer = ActionDto.serializer(), string = readText())
        return assertNotNull(dto.toOttoActionEntity(id = name).toOttoAction(pin = pin, verifier = verifier), name)
    }
}

private const val FIXTURES = 8
private val SIGNED = setOf("done.json", "open-command.json", "open-escapes.json", "open-script.json", "running.json")
