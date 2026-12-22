package io.thernal.otto.features.otto.impl.data.mapper

import io.thernal.otto.features.otto.impl.OttoFixtures
import io.thernal.otto.features.otto.impl.domain.model.OttoActionArg
import io.thernal.otto.features.otto.impl.domain.model.OttoActionScript
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class OttoActionDigestMapperTest {
    private val card = OttoFixtures.action()

    @Test
    fun `the digest is the lowercase hex of a sha-256`() {
        assertEquals(DIGEST_LENGTH, card.toDigest().length)
        assertEquals(card.toDigest().lowercase(), card.toDigest())
    }

    @Test
    fun `the digest of the tagging card is the one the Mac computes`() {
        val fixture = OttoFixtures.action(macId = "q7ZpX2mN4vB8kT1w")

        assertEquals("acd77a0636ca34058a4c2a1dfd147ee2f089fa37e01085c0c2f765f1f7e3f9c7", fixture.toDigest())
    }

    @Test
    fun `a changed argument changes the digest`() {
        val args = card.run.args.toMutableList().apply { this[0] = OttoActionArg.Value(value = "tag2") }

        assertNotEquals(card.toDigest(), card.copy(run = card.run.copy(args = args)).toDigest())
    }

    @Test
    fun `an argument that is an input is not the same as a value of that name`() {
        val args = card.run.args.toMutableList().apply { this[1] = OttoActionArg.Value(value = "version") }

        assertNotEquals(card.toDigest(), card.copy(run = card.run.copy(args = args)).toDigest())
    }

    @Test
    fun `a changed script text changes the digest`() {
        val script = OttoActionScript(sha256 = "e8bc", text = "#!/bin/sh\ndf -h /\n")
        val scripted = card.copy(run = card.run.copy(script = script))

        val rewritten = script.copy(text = "#!/bin/sh\nrm -rf ~\n")

        assertNotEquals(scripted.toDigest(), scripted.copy(run = scripted.run.copy(script = rewritten)).toDigest())
    }

    @Test
    fun `a changed folder or program or Mac or input changes the digest`() {
        val digests = setOf(
            card.toDigest(),
            card.copy(run = card.run.copy(cwd = "~")).toDigest(),
            card.copy(run = card.run.copy(program = "/usr/bin/git")).toDigest(),
            card.copy(macId = "another").toDigest(),
            card.copy(inputs = card.inputs.drop(1)).toDigest(),
            card.copy(inputs = card.inputs.map { input -> input.copy(options = input.options.reversed()) }).toDigest(),
        )

        assertEquals(DIGESTS, digests.size)
    }

    @Test
    fun `what the card keeps is what its digest is taken from`() {
        assertEquals(card.computedDigest, card.toDigest())
    }

    @Test
    fun `empty arguments and inputs are left out as the Mac leaves them`() {
        val bare = card.copy(run = card.run.copy(args = emptyList()), inputs = emptyList())
        val again = bare.copy(run = bare.run.copy(script = null))

        assertEquals(bare.toDigest(), again.toDigest())
    }
}

private const val DIGEST_LENGTH = 64
private const val DIGESTS = 6
