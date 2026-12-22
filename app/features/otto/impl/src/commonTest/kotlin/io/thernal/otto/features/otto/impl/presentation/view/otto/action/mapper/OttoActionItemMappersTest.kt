package io.thernal.otto.features.otto.impl.presentation.view.otto.action.mapper

import io.thernal.otto.features.otto.impl.OttoFixtures
import io.thernal.otto.features.otto.impl.domain.model.OttoAction
import io.thernal.otto.features.otto.impl.domain.model.OttoActionResult
import io.thernal.otto.features.otto.impl.domain.model.OttoActionState
import io.thernal.otto.features.otto.impl.domain.model.OttoActionTrust
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionArgItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionPhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionTrustItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoMessageItem
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OttoActionItemMappersTest {
    private val card = OttoFixtures.action(expiresAt = EXPIRES_AT, taskId = "t")

    @Test
    fun `an open card shows the minutes it has left rounded up`() {
        assertEquals(30, card.item(now = EXPIRES_AT - MINUTE * 30).minutesLeft)
        assertEquals(30, card.item(now = EXPIRES_AT - MINUTE * 29 - 1).minutesLeft)
        assertEquals(1, card.item(now = EXPIRES_AT - 1).minutesLeft)
    }

    @Test
    fun `an open card past its time is expired with nothing left`() {
        val item = card.item(now = EXPIRES_AT)

        assertEquals(OttoActionPhase.Expired, item.phase)
        assertEquals(0, item.minutesLeft)
    }

    @Test
    fun `the arguments are shown with the inputs marked by their labels`() {
        val item = card.item(now = 0L)

        assertEquals(
            listOf(
                OttoActionArgItem(text = "tag", isInput = false),
                OttoActionArgItem(text = "-a", isInput = false),
                OttoActionArgItem(text = "Version", isInput = true),
                OttoActionArgItem(text = "-m", isInput = false),
                OttoActionArgItem(text = "Release notes", isInput = true),
            ),
            item.run.args,
        )
        assertEquals("~/Desktop/Projects/Shopfront", item.run.cwd)
        assertEquals(listOf("version", "notes"), item.inputs.map { input -> input.id })
        assertEquals(listOf("Fixes", "New features"), item.inputs.last().options)
        assertTrue(item.inputs.last().isChoice)
    }

    @Test
    fun `a finished card keeps its exit code and output and a closed one its reason`() {
        val done = card.copy(
            state = OttoActionState.Failed,
            result = OttoActionResult(exitCode = 1, output = "boom", error = null, at = 1L),
        )
        val declined = card.copy(
            state = OttoActionState.Declined,
            result = OttoActionResult(exitCode = null, output = null, error = "declined by the owner", at = 1L),
        )

        val failed = done.item(now = 0L)
        assertEquals(OttoActionPhase.Failed, failed.phase)
        assertEquals(1, failed.exitCode)
        assertEquals("boom", failed.output)
        assertEquals("declined by the owner", declined.item(now = 0L).error)
    }

    @Test
    fun `a card whose digest is not the phone's says so and the phone's ability to run is carried`() {
        val forged = OttoFixtures.action(digest = "0".repeat(DIGEST_LENGTH))

        assertFalse(forged.item(now = 0L).isDigestMatching)
        assertTrue(card.item(now = 0L).isDigestMatching)
        assertFalse(card.toOttoActionItem(now = 0L, isRunAvailable = false, isScreenLockSet = true).isRunAvailable)
        assertFalse(card.toOttoActionItem(now = 0L, isRunAvailable = true, isScreenLockSet = false).isScreenLockSet)
    }

    @Test
    fun `a card shows how it checked against the pin and the keys that signed it`() {
        val expected = mapOf(
            OttoActionTrust.Verified to OttoActionTrustItem.Verified,
            OttoActionTrust.NoPin to OttoActionTrustItem.NoPin,
            OttoActionTrust.OtherKey to OttoActionTrustItem.OtherKey,
            OttoActionTrust.Unsigned to OttoActionTrustItem.Unsigned,
            OttoActionTrust.Forged to OttoActionTrustItem.Forged,
        )

        for ((trust, item) in expected) {
            assertEquals(item, card.copy(trust = trust).item(now = 0L).trust)
        }
        assertEquals(OttoFixtures.KID, card.item(now = 0L).kid)
    }

    @Test
    fun `a message carries the id of its card`() {
        val message = OttoFixtures.message(id = "1", taskId = "t", createdAt = 1L, actionId = "-action")

        assertEquals("-action", message.toOttoMessageItem(timeZone = TimeZone.UTC, today = 0L).actionId)
    }
}

/** On a phone that can run cards and has a screen lock. */
private fun OttoAction.item(now: Long): OttoActionItem {
    return toOttoActionItem(now = now, isRunAvailable = true, isScreenLockSet = true)
}

private const val MINUTE = 60_000L
private const val EXPIRES_AT = 10_000_000L
private const val DIGEST_LENGTH = 64
