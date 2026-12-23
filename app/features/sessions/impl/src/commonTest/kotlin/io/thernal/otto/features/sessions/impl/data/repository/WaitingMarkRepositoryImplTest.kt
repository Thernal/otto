package io.thernal.otto.features.sessions.impl.data.repository

import io.thernal.otto.core.storage.api.data.stringKey
import io.thernal.otto.core.storage.testing.FakeKeyValueStore
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.api.domain.model.WaitingMark
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class WaitingMarkRepositoryImplTest {
    private val keyValueStore = FakeKeyValueStore()
    private val repository = WaitingMarkRepositoryImpl(keyValueStore = keyValueStore)

    @Test
    fun `a mark holds until its agent finishes again, and goes with its agent`() = runTest {
        val first = session(id = "a", finishedAt = 5)
        val second = session(id = "b", finishedAt = 6)
        repository.mark(mark = WaitingMark.Done, sessions = listOf(first), live = listOf(first, second))

        assertEquals(true, repository.marks().first().has(WaitingMark.Done, session = first))
        assertEquals(false, repository.marks().first().has(WaitingMark.Read, session = first))
        assertEquals(false, repository.marks().first().has(WaitingMark.Done, session = first.copy(finishedAt = 7)))

        repository.mark(mark = WaitingMark.Done, sessions = listOf(second), live = listOf(second))
        assertEquals(false, repository.marks().first().has(WaitingMark.Done, session = first))
        assertEquals(true, repository.marks().first().has(WaitingMark.Done, session = second))

        repository.unmark(mark = WaitingMark.Done, session = second)
        assertEquals(false, repository.marks().first().has(WaitingMark.Done, session = second))
    }

    @Test
    fun `what an older version kept as looked at is done`() = runTest {
        keyValueStore.set(key = stringKey("sessions_finished_seen"), value = "mac|a\t5\nbroken")

        assertEquals(
            true,
            repository.marks().first().has(WaitingMark.Done, session = session(id = "a", finishedAt = 5)),
        )
    }

    private fun session(
        id: String,
        finishedAt: Long,
    ): LiveSession {
        return LiveSession(
            macId = "mac",
            id = id,
            accountId = "account",
            alias = "personal",
            project = "app",
            cwd = "~/app",
            state = SessionState.Done,
            title = null,
            lastLine = null,
            model = null,
            context = null,
            isInTmux = true,
            updatedAt = finishedAt,
            finishedAt = finishedAt,
        )
    }
}
