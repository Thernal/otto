package io.thernal.otto.features.sessions.impl.presentation.view.closed

import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.sessions.impl.archived
import io.thernal.otto.features.sessions.impl.domain.model.HistoryMessage
import io.thernal.otto.features.sessions.impl.domain.model.HistoryPage
import io.thernal.otto.features.sessions.impl.domain.model.HistoryRole
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.presentation.view.closed.contract.ClosedChatIntent
import io.thernal.otto.features.sessions.impl.presentation.view.closed.contract.ClosedChatState
import io.thernal.otto.features.sessions.impl.presentation.view.closed.mapper.toClosedChatHead
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone

class ClosedChatLogicTest {
    private val sessionRepository = mock<SessionRepository> {
        everySuspend { archivedHistory("on", "s1", null) } returns
            HistoryPage(messages = listOf(message("a2", "Done.")), before = "a2")
        everySuspend { archivedHistory("on", "s1", "a2") } returns
            HistoryPage(messages = listOf(message("a1", "On it.")), before = null)
    }

    @Test
    fun `it opens on the newest page and reads the earlier ones above it`() = runTest {
        storeTest(initial(), logic()) {
            skipAll()
            assertEquals(listOf("Done."), state.messages.map { it.text })
            assertEquals("a2", state.before)

            send(ClosedChatIntent.LoadEarlier)
            skipAll()
            assertEquals(listOf("On it.", "Done."), state.messages.map { it.text })
            assertNull(state.before)
        }
    }

    @Test
    fun `a chat that cannot be read says why and is read again`() = runTest {
        everySuspend { sessionRepository.archivedHistory(any(), any(), any()) } throws
            Failure(message = "The Mac did not answer")
        storeTest(initial(), logic()) {
            skipAll()
            assertEquals("The Mac did not answer", state.problem)

            everySuspend { sessionRepository.archivedHistory(any(), any(), any()) } returns
                HistoryPage(messages = listOf(message("a2", "Done.")), before = null)
            send(ClosedChatIntent.Reload)
            skipAll()
            assertNull(state.problem)
            assertEquals(1, state.messages.size)
        }
    }

    @Test
    fun `the head says how it ended and what came of it`() {
        val head = archived("s1", closedAt = 0).toClosedChatHead(
            now = Instant.fromEpochMilliseconds(0),
            timeZone = TimeZone.UTC,
        )

        assertEquals("Today 00:00", head.closed)
        assertEquals("Sonnet", head.model)
        assertEquals("Every push carries a route.", head.result)
        assertEquals("feat/push-route · 52m", head.work)
    }

    private fun initial(): ClosedChatState {
        return ClosedChatState(
            head = archived("s1").toClosedChatHead(now = Instant.fromEpochMilliseconds(0), timeZone = TimeZone.UTC),
        )
    }

    private fun logic(): ClosedChatLogic {
        return ClosedChatLogic(
            agent = archived("s1"),
            sessionRepository = sessionRepository,
            timeZone = { TimeZone.UTC },
        )
    }
}

private fun message(
    id: String,
    text: String,
): HistoryMessage {
    return HistoryMessage(id = id, role = HistoryRole.Assistant, text = text, at = 0)
}
