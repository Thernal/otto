package io.thernal.otto.features.sessions.impl.data.repository

import dev.mokkery.answering.returns
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verifySuspend
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.firebase.database.testing.FakeRealtimeDatabase
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.sessions.impl.domain.model.ScreenPast
import io.thernal.otto.features.sessions.impl.data.source.FakeHistoryLocalDataSource
import io.thernal.otto.features.sessions.impl.data.source.SessionRemoteDataSourceImpl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class SessionArchiveRepositoryTest {
    private val realtimeDatabase = FakeRealtimeDatabase()
    private val commandSharedRepository = mock<CommandSharedRepository>()
    private val sessionRepository = SessionRepositoryImpl(
        sessionRemoteDataSource = SessionRemoteDataSourceImpl(realtimeDatabase = realtimeDatabase),
        commandSharedRepository = commandSharedRepository,
        historyLocalDataSource = FakeHistoryLocalDataSource(),
    )

    @Test
    fun `the archive of every computer is read the last closed first`() = runTest {
        realtimeDatabase.set("archive/mac-a/s1", buildJsonObject { put("closed", 1) })
        realtimeDatabase.set("archive/mac-b/s2", buildJsonObject { put("closed", 2) })

        val closed = sessionRepository.archive().first()

        assertEquals(listOf("s2", "s1"), closed.map { agent -> agent.sessionId })
        assertEquals("mac-b", closed.first().macId)
    }

    @Test
    fun `a search asks the computer for its closed chats holding the words`() = runTest {
        answers(
            """{"results":[{"sessionId":"s1","name":"Push routes","closed":5,"state":"done","hit":"…a deep link…"}]}""",
        )

        val found = sessionRepository.searchArchive(macId = "mac-a", query = "deep link").single()

        assertEquals("mac-a", found.macId)
        assertEquals("s1", found.sessionId)
        assertEquals("…a deep link…", found.hit)
        verifySuspend {
            commandSharedRepository.run("mac-a", CommandName.ArchiveSearch, mapOf("q" to "deep link"))
        }
    }

    @Test
    fun `a closed chat is opened a page at a time`() = runTest {
        answers("""{"messages":[{"id":"u1","role":"user","text":"Go.","at":1}],"before":"u1"}""")

        val page = sessionRepository.archivedHistory(macId = "mac-a", sessionId = "s1", before = "8b21")

        assertEquals(listOf("Go."), page.messages.map { message -> message.text })
        assertEquals("u1", page.before)
        verifySuspend {
            commandSharedRepository.run(
                "mac-a",
                CommandName.ArchiveOpen,
                mapOf("sessionId" to "s1", "before" to "8b21"),
            )
        }
    }

    @Test
    fun `the lines over a screen are its text and width, none when its computer has none to give`() = runTest {
        answers("""{"text":"one\ntwo","cols":57}""")
        val past = sessionRepository.screenPast(macId = "mac-a", sessionId = "s1", lines = 600)

        assertEquals(ScreenPast(text = "one\ntwo", cols = 57), past)
        verifySuspend {
            commandSharedRepository.run("mac-a", CommandName.ScreenPast, mapOf("sessionId" to "s1", "lines" to "600"))
        }

        everySuspend { commandSharedRepository.run(any(), any(), any()) } returns CommandOutcome.Failed("no command")
        assertEquals(null, sessionRepository.screenPast(macId = "mac-a", sessionId = "s1", lines = 600))
        everySuspend { commandSharedRepository.run(any(), any(), any()) } returns CommandOutcome.Unanswered
        assertFailsWith<Failure> { sessionRepository.screenPast(macId = "mac-a", sessionId = "s1", lines = 600) }
    }

    @Test
    fun `a computer that refuses or answers nonsense fails the search`() = runTest {
        everySuspend { commandSharedRepository.run(any(), any(), any()) } returns CommandOutcome.Failed("no q")
        assertEquals(
            "no q",
            assertFailsWith<Failure> { sessionRepository.searchArchive(macId = "mac-a", query = "x") }.message,
        )

        answers("nonsense")
        assertFailsWith<Failure> { sessionRepository.searchArchive(macId = "mac-a", query = "x") }
    }

    private fun answers(output: String) {
        everySuspend { commandSharedRepository.run(any(), any(), any()) } returns CommandOutcome.Done(output)
    }
}
