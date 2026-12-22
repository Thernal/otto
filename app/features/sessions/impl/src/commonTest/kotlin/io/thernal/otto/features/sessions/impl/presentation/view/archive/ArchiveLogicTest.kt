package io.thernal.otto.features.sessions.impl.presentation.view.archive

import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode
import dev.mokkery.verifySuspend
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.impl.archived
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.presentation.view.archive.contract.ArchiveIntent
import io.thernal.otto.features.sessions.impl.presentation.view.archive.contract.ArchiveState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone

class ArchiveLogicTest {
    private val sessionRepository = mock<SessionRepository> {
        every { archive() } returns flowOf(
            listOf(archived("today", closedAt = NOW - HOUR), archived("before", closedAt = NOW - 2 * DAY)),
        )
        every { macs() } returns flowOf(listOf(mac("on", seenAt = NOW), mac("off", seenAt = 0)))
        everySuspend { searchArchive(any(), any()) } returns
            listOf(archived("found", closedAt = NOW - DAY, hit = "…a deep link…"))
    }

    @Test
    fun `without a search every closed chat is listed by day`() = runTest {
        storeTest(ArchiveState(), logic()) {
            subscribe()
            skipAll()

            assertEquals(listOf("Today", "Monday"), state.days.map { day -> day.label })
            assertEquals(2, state.count)
            assertNull(state.found)
        }
        verifySuspend(VerifyMode.exactly(0)) { sessionRepository.searchArchive(any(), any()) }
    }

    @Test
    fun `typing searches the online computers once it rests`() = runTest {
        storeTest(ArchiveState(), logic()) {
            subscribe()
            send(ArchiveIntent.Query("deep"))
            advance(TYPING)
            send(ArchiveIntent.Query("deep link"))
            advance(TYPING)
            verifySuspend(VerifyMode.exactly(0)) { sessionRepository.searchArchive(any(), any()) }
            assertTrue(state.isSearching)

            advance(REST)
            skipAll()

            assertFalse(state.isSearching)
            assertEquals(1, state.found)
            assertEquals(listOf("deep", "link"), state.marks.toList())
            assertEquals("off", state.unsearched)
            assertEquals(listOf("Yesterday"), state.days.map { day -> day.label })
            assertEquals("…a deep link…", state.days.single().rows.single().entry.result)
        }
        verifySuspend(VerifyMode.exactly(1)) { sessionRepository.searchArchive("on", "deep link") }
        verifySuspend(VerifyMode.exactly(0)) { sessionRepository.searchArchive(any(), "deep") }
    }

    @Test
    fun `clearing the search drops it and lists everything again`() = runTest {
        storeTest(ArchiveState(), logic()) {
            subscribe()
            send(ArchiveIntent.Query("deep"))
            advance(TYPING)
            send(ArchiveIntent.Query(""))
            advance(REST)
            skipAll()

            assertEquals(2, state.days.size)
            assertFalse(state.isSearching)
        }
        verifySuspend(VerifyMode.exactly(0)) { sessionRepository.searchArchive(any(), any()) }
    }

    @Test
    fun `an answer to an older search changes nothing`() = runTest {
        everySuspend { sessionRepository.searchArchive(any(), "slow") } calls {
            delay(SLOW)
            listOf(archived("stale"))
        }
        storeTest(ArchiveState(), logic()) {
            subscribe()
            send(ArchiveIntent.Query("slow"))
            advance(REST)
            send(ArchiveIntent.Query("deep"))
            advance(SLOW)
            skipAll()

            assertEquals("on/found", state.days.single().rows.single().key)
        }
    }

    @Test
    fun `a search no computer answers says so and can be tried again`() = runTest {
        everySuspend { sessionRepository.searchArchive(any(), any()) } throws Failure(message = "no answer")
        storeTest(ArchiveState(), logic()) {
            subscribe()
            send(ArchiveIntent.Query("deep"))
            advance(REST)
            skipAll()
            assertTrue(state.hasFailed)
            assertNull(state.found)

            everySuspend { sessionRepository.searchArchive(any(), any()) } returns emptyList()
            send(ArchiveIntent.Retry)
            skipAll()
            assertFalse(state.hasFailed)
            assertEquals(0, state.found)
        }
    }

    private fun logic(): ArchiveLogic {
        return ArchiveLogic(
            sessionRepository = sessionRepository,
            clock = object : Clock {
                override fun now(): Instant {
                    return Instant.fromEpochMilliseconds(NOW)
                }
            },
            timeZone = { TimeZone.UTC },
        )
    }
}

private fun mac(
    id: String,
    seenAt: Long,
): Mac {
    return Mac(id = id, name = id, aliases = emptyMap(), lastSeenAt = seenAt)
}

/** Wednesday 2026-10-28, 12:00 UTC. */
private const val NOW = 1_793_188_800_000L
private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR
private const val TYPING = 100L
private const val REST = 500L
private const val SLOW = 5_000L
