package io.thernal.otto.features.people.impl.presentation.view.person

import com.composables.icons.lucide.Check
import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.people.impl.FakePeopleRepository
import io.thernal.otto.features.people.impl.presentation.preview.PreviewPerson
import io.thernal.otto.features.people.impl.presentation.preview.PreviewRequest
import io.thernal.otto.features.people.impl.presentation.view.person.contract.PersonEffect
import io.thernal.otto.features.people.impl.presentation.view.person.contract.PersonIntent
import io.thernal.otto.features.people.impl.presentation.view.person.contract.PersonState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone

class PersonLogicTest {
    private val asks = PreviewPerson.copy(isIn = false, number = "472916", always = emptyList())
    private val people = FakePeopleRepository().apply { people.value = listOf(asks) }

    private fun logic(): PersonLogic {
        return PersonLogic(
            personId = "person-1",
            peopleRepository = people,
            clock = object : Clock {
                override fun now(): Instant = Instant.fromEpochMilliseconds(NOW)
            },
            timeZone = TimeZone.UTC,
        )
    }

    @Test
    fun `the same code lets them in once the owner is checked`() = runTest {
        storeTest(PersonState(), logic()) {
            skipAll()
            send(PersonIntent.SameCode)
            expectEffect(PersonEffect.Check(person = asks))
            assertEquals(emptyList(), people.sent)

            send(PersonIntent.Confirmed(person = asks))
            skipAll()

            assertEquals(listOf("add person-1 472916"), people.sent)
        }
    }

    @Test
    fun `another code keeps them out`() = runTest {
        storeTest(PersonState(), logic()) {
            skipAll()
            send(PersonIntent.OtherCode)
            skipAll()

            assertEquals(listOf("remove person-1"), people.sent)
        }
    }

    @Test
    fun `what they asked stands by its time today and by its day before`() = runTest {
        people.requests.value = listOf(
            PreviewRequest.copy(id = "today", createdAt = NOW - 60_000),
            PreviewRequest.copy(id = "yesterday", createdAt = NOW - 24 * 3_600_000),
            PreviewRequest.copy(id = "another person's", personId = "person-2"),
        )

        storeTest(PersonState(), logic()) {
            skipAll()

            assertEquals(listOf("today" to "09:59", "yesterday" to "Yesterday"), state.asked.map { it.id to it.at })
        }
    }

    @Test
    fun `a person removed takes their page with them`() = runTest {
        people.people.value = listOf(PreviewPerson)
        storeTest(PersonState(), logic()) {
            skipAll()
            people.people.value = emptyList()
            testScheduler.runCurrent()

            expectState { copy(person = null) }
            expectEffect(PersonEffect.Gone)
        }
    }

    private companion object {
        /** 2026-12-26 10:00 UTC. */
        const val NOW = 1_798_279_200_000
    }
}
