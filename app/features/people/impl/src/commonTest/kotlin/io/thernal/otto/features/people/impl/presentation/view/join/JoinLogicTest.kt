package io.thernal.otto.features.people.impl.presentation.view.join

import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.people.impl.FakePeopleRepository
import io.thernal.otto.features.people.impl.presentation.view.join.contract.JoinIntent
import io.thernal.otto.features.people.impl.presentation.view.join.contract.JoinState
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

class JoinLogicTest {
    private val people = FakePeopleRepository()

    private fun logic(): JoinLogic {
        val sessions = mock<SessionSharedRepository> {
            every { macs() } returns flowOf(
                listOf(Mac(id = "m1", name = "Work-Mac", aliases = emptyMap(), lastSeenAt = NOW)),
            )
        }
        return JoinLogic(
            link = "otto://join?code=c0de",
            peopleRepository = people,
            sessionSharedRepository = sessions,
            clock = object : Clock {
                override fun now(): Instant = Instant.fromEpochMilliseconds(NOW)
            },
        )
    }

    @Test
    fun `a name is asked for before anything is sent`() = runTest {
        storeTest(JoinState(), logic()) {
            skipAll()
            send(JoinIntent.Join)
            skipAll()

            assertEquals(emptyList(), people.sent)
        }
    }

    @Test
    fun `the owner's computer joins once they are checked, and the number is shown`() = runTest {
        storeTest(JoinState(), logic()) {
            skipAll()
            send(JoinIntent.ChangeName("Mira"))
            send(JoinIntent.Join)
            skipAll()
            assertEquals(emptyList(), people.sent)

            send(JoinIntent.Confirmed)
            skipAll()

            assertEquals(listOf("join m1 otto://join?code=c0de Mira"), people.sent)
            assertEquals("472916", state.joining?.number)
        }
    }

    private companion object {
        const val NOW = 1_798_279_200_000
    }
}
