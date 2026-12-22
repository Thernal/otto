package io.thernal.otto.features.otto.impl.domain.model

import io.thernal.otto.features.otto.impl.OttoFixtures
import kotlin.test.Test
import kotlin.test.assertEquals

class OttoActionRulesTest {
    private val card = OttoFixtures.action(expiresAt = EXPIRES_AT)

    @Test
    fun `an open card runs until its time and is expired from then on`() {
        assertEquals(null, card.blockAt(now = EXPIRES_AT - 1))
        assertEquals(OttoActionBlock.Expired, card.blockAt(now = EXPIRES_AT))
        assertEquals(OttoActionState.Expired, card.stateAt(now = EXPIRES_AT + 1))
        assertEquals(OttoActionState.Open, card.stateAt(now = EXPIRES_AT - 1))
    }

    @Test
    fun `a card that is not open cannot run and keeps its state past its time`() {
        for (state in OttoActionState.entries - OttoActionState.Open - OttoActionState.Expired) {
            val closed = OttoFixtures.action(state = state, expiresAt = EXPIRES_AT)

            assertEquals(OttoActionBlock.Closed, closed.blockAt(now = 0L), state.name)
            assertEquals(state, closed.stateAt(now = EXPIRES_AT + 1), state.name)
        }
    }

    @Test
    fun `a card whose digest differs from the phone's cannot run`() {
        val forged = OttoFixtures.action(digest = "0".repeat(DIGEST_LENGTH))

        assertEquals(OttoActionBlock.DigestMismatch, forged.blockAt(now = 0L))
    }

    @Test
    fun `only a verified card can run`() {
        for (trust in OttoActionTrust.entries - OttoActionTrust.Verified) {
            val unverified = OttoFixtures.action(expiresAt = EXPIRES_AT, trust = trust)

            assertEquals(OttoActionBlock.Unverified, unverified.blockAt(now = 0L), trust.name)
        }
    }

    @Test
    fun `every input must be filled`() {
        assertEquals(setOf("notes"), card.invalidInputIds(mapOf("version" to "2.4.0")))
        assertEquals(setOf("version"), card.invalidInputIds(mapOf("version" to " ", "notes" to "Fixes")))
        assertEquals(emptySet(), card.invalidInputIds(mapOf("version" to "2.4.0", "notes" to "Fixes")))
    }

    @Test
    fun `a choice is one of its options`() {
        assertEquals(setOf("notes"), card.invalidInputIds(mapOf("version" to "2.4.0", "notes" to "Everything")))
    }

    @Test
    fun `a text is at most 2000 characters`() {
        val given = mapOf("notes" to "Fixes")

        val atLimit = given + ("version" to "v".repeat(OTTO_ACTION_TEXT_LIMIT))
        val overLimit = given + ("version" to "v".repeat(OTTO_ACTION_TEXT_LIMIT + 1))

        assertEquals(emptySet(), card.invalidInputIds(atLimit))
        assertEquals(setOf("version"), card.invalidInputIds(overLimit))
    }

    @Test
    fun `a value for an input the card does not have is invalid`() {
        val given = mapOf("version" to "2.4.0", "notes" to "Fixes", "extra" to "x")

        assertEquals(setOf("extra"), card.invalidInputIds(given))
    }

    @Test
    fun `a card with no inputs takes none`() {
        val plain = OttoFixtures.action(inputs = emptyList(), run = OttoFixtures.tagRun().copy(args = emptyList()))

        assertEquals(emptySet(), plain.invalidInputIds(emptyMap()))
        assertEquals(setOf("version"), plain.invalidInputIds(mapOf("version" to "x")))
    }
}

private const val EXPIRES_AT = 1_000L
private const val DIGEST_LENGTH = 64
