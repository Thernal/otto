package io.thernal.otto.features.sessions.impl.data.repository

import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.sessions.impl.data.source.PlayerLocalDataSource
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import io.thernal.otto.core.domain.failure.Failure
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ReadingRepositoryImplTest {
    private val commandSharedRepository = mock<CommandSharedRepository>()
    private val readingRepository = ReadingRepositoryImpl(
        playerLocalDataSource = mock<PlayerLocalDataSource>(),
        commandSharedRepository = commandSharedRepository,
    )

    @Test
    fun `tts names the message and answers with its sound`() = runTest {
        everySuspend {
            commandSharedRepository.run(
                any(),
                any(),
                any(),
            )
        } calls { (macId: String, name: CommandName, args: Map<String, String>) ->
            assertEquals(MAC_ID, macId)
            assertEquals(CommandName.Tts, name)
            assertEquals(mapOf("sessionId" to SESSION_ID, "messageId" to "a1"), args)
            CommandOutcome.Done(output = """{"mime":"audio/mp4","durationMs":2400,"data":"QUFD"}""")
        }

        val speech = readingRepository.speech(macId = MAC_ID, sessionId = SESSION_ID, messageId = "a1")

        assertContentEquals("AAC".encodeToByteArray(), speech.bytes)
        assertEquals(2400, speech.durationMs)
    }

    @Test
    fun `a Mac that did not say it says why`() = runTest {
        everySuspend { commandSharedRepository.run(any(), any(), any()) } returns
            CommandOutcome.Failed(error = "no such message in the transcript")

        val failure = assertFailsWith<Failure> {
            readingRepository.speech(macId = MAC_ID, sessionId = SESSION_ID, messageId = "a9")
        }

        assertEquals("no such message in the transcript", failure.message)
    }
}

private const val MAC_ID = "q7ZpX2mN4vB8kT1w"
private const val SESSION_ID = "5f1c2e9a"
