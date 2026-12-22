package io.thernal.otto.features.otto.impl.presentation.mapper

import io.thernal.otto.features.otto.impl.OttoFixtures
import io.thernal.otto.features.otto.impl.domain.model.OttoActionState
import kotlin.test.Test
import kotlin.test.assertEquals

class OttoActionMappersTest {
    @Test
    fun `a card waits for the owner while it is open and not out of time`() {
        val all = listOf(
            OttoFixtures.action(id = "open", expiresAt = NOW + 1),
            OttoFixtures.action(id = "late", expiresAt = NOW),
            OttoFixtures.action(id = "done", state = OttoActionState.Done),
            OttoFixtures.action(id = "running", state = OttoActionState.Running),
        )

        assertEquals(listOf("open"), all.openAt(now = NOW).map { card -> card.id })
    }
}

private const val NOW = 5_000L
