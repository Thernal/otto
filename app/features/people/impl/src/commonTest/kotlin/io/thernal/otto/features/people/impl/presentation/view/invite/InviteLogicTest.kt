package io.thernal.otto.features.people.impl.presentation.view.invite

import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.people.impl.FakePeopleRepository
import io.thernal.otto.features.people.impl.presentation.preview.PreviewPerson
import io.thernal.otto.features.people.impl.presentation.view.invite.contract.InviteEffect
import io.thernal.otto.features.people.impl.presentation.view.invite.contract.InviteIntent
import io.thernal.otto.features.people.impl.presentation.view.invite.contract.InviteState
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

class InviteLogicTest {
    private val people = FakePeopleRepository()
    private val work = Mac(id = "m1", name = "Work-Mac", aliases = emptyMap(), lastSeenAt = NOW)
    private val home = Mac(id = "m2", name = "Home-Mac", aliases = emptyMap(), lastSeenAt = NOW)

    private fun logic(vararg macs: Mac): InviteLogic {
        val sessions = mock<SessionSharedRepository> { every { macs() } returns flowOf(macs.toList()) }
        return InviteLogic(
            peopleRepository = people,
            sessionSharedRepository = sessions,
            clock = object : Clock {
                override fun now(): Instant = Instant.fromEpochMilliseconds(NOW)
            },
        )
    }

    @Test
    fun `the only computer online invites, and whoever takes it is shown`() = runTest {
        storeTest(InviteState(), logic(work, home.copy(lastSeenAt = 0))) {
            skipAll()
            assertEquals(listOf("invite m1"), people.sent)
            assertEquals("otto://join?code=c0de", state.invite?.url)

            people.people.value = listOf(PreviewPerson.copy(isIn = false))
            testScheduler.runCurrent()
            expectEffect(InviteEffect.Claimed(personId = "person-1"))
        }
    }

    @Test
    fun `with two online the owner says which`() = runTest {
        storeTest(InviteState(), logic(work, home)) {
            skipAll()
            assertEquals(emptyList(), people.sent)

            send(InviteIntent.Choose(macId = "m2"))
            skipAll()
            assertEquals(listOf("invite m2"), people.sent)
        }
    }

    @Test
    fun `with none online it says so and tries again`() = runTest {
        storeTest(InviteState(), logic()) {
            skipAll()

            assertEquals(true, state.hasFailed)
        }
    }

    private companion object {
        const val NOW = 1_798_279_200_000
    }
}
