package io.thernal.otto.features.sessions.impl.data.repository

import dev.mokkery.answering.calls
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import io.thernal.otto.core.firebase.database.testing.FakeRealtimeDatabase
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.sessions.impl.data.source.FakeHistoryLocalDataSource
import io.thernal.otto.features.sessions.impl.data.source.SessionRemoteDataSourceImpl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

class SessionHistoryRepositoryTest {
    private var answer = ""
    private val asked = mutableListOf<Map<String, String>>()
    private val commandSharedRepository = mock<CommandSharedRepository> {
        everySuspend { run(any(), any(), any()) } calls { (_: String, _: CommandName, args: Map<String, String>) ->
            asked += args
            CommandOutcome.Done(output = answer)
        }
    }
    private val historyLocalDataSource = FakeHistoryLocalDataSource()
    private val sessionRepository = SessionRepositoryImpl(
        sessionRemoteDataSource = SessionRemoteDataSourceImpl(realtimeDatabase = FakeRealtimeDatabase()),
        commandSharedRepository = commandSharedRepository,
        historyLocalDataSource = historyLocalDataSource,
    )

    @Test
    fun `every page read is kept, the newest laid over what was kept from its first message on`() = runTest {
        read(ids = listOf("m3", "m4"), pageBefore = "m3", before = null)
        read(ids = listOf("m1", "m2"), pageBefore = null, before = "m3")
        read(ids = listOf("m4", "m5"), pageBefore = "m4", before = null)

        val kept = sessionRepository.keptHistory(macId = MAC_ID, sessionId = SESSION_ID)

        assertEquals(listOf("m1", "m2", "m3", "m4", "m5"), kept?.messages?.map { message -> message.id })
        assertEquals(null, kept?.before)
    }

    @Test
    fun `a newest page that does not reach what was kept takes its place`() = runTest {
        read(ids = listOf("m1", "m2"), pageBefore = null, before = null)
        read(ids = listOf("m9", "m10"), pageBefore = "m9", before = null)

        val kept = sessionRepository.keptHistory(macId = MAC_ID, sessionId = SESSION_ID)

        assertEquals(listOf("m9", "m10"), kept?.messages?.map { message -> message.id })
        assertEquals("m9", kept?.before)
    }

    @Test
    fun `the newest is what came after the last message kept, laid after it`() = runTest {
        read(ids = listOf("m1", "m2"), pageBefore = "m1", before = null)
        answer = """{"messages":[{"id":"m3","role":"tool","text":"Bash ls","at":2}],"after":"m2"}"""

        val page = sessionRepository.history(macId = MAC_ID, sessionId = SESSION_ID, before = null)

        assertEquals("m2", asked.last()["after"])
        assertEquals(null, asked.last()["before"])
        // The chat gets what it holds with what is new after it.
        assertEquals(listOf("m1", "m2", "m3"), page.messages.map { message -> message.id })
        assertEquals("m1", page.before)
        val kept = sessionRepository.keptHistory(macId = MAC_ID, sessionId = SESSION_ID)
        assertEquals(listOf("m1", "m2", "m3"), kept?.messages?.map { message -> message.id })
    }

    @Test
    fun `a push keeps what the agent wrote since`() = runTest {
        read(ids = listOf("m1"), pageBefore = null, before = null)
        answer = """{"messages":[{"id":"m2","role":"assistant","text":"Done.","at":2}],"after":"m1"}"""

        sessionRepository.keepHistory(macId = MAC_ID, sessionId = SESSION_ID)

        val kept = sessionRepository.keptHistory(macId = MAC_ID, sessionId = SESSION_ID)
        assertEquals(listOf("m1", "m2"), kept?.messages?.map { message -> message.id })
    }

    @Test
    fun `nothing read, nothing kept`() = runTest {
        assertEquals(null, sessionRepository.keptHistory(macId = MAC_ID, sessionId = SESSION_ID))
    }

    /** The computer answers the page of [ids], older ones going on at [pageBefore]; it is read as [before] asks. */
    private suspend fun read(
        ids: List<String>,
        pageBefore: String?,
        before: String?,
    ) {
        val messages = ids.joinToString(separator = ",") { id -> """{"id":"$id","role":"user","text":"$id","at":1}""" }
        val cursor = pageBefore?.let { id -> ""","before":"$id"""" }.orEmpty()
        answer = """{"messages":[$messages]$cursor}"""
        sessionRepository.history(macId = MAC_ID, sessionId = SESSION_ID, before = before)
    }

    private companion object {
        const val MAC_ID = "mac-a"
        const val SESSION_ID = "s1"
    }
}
