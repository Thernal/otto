package io.thernal.otto.features.sessions.impl.presentation.view.group.notes

import dev.mokkery.answering.calls
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.core.protocol.reply.replyLines
import io.thernal.otto.core.testing.StoreTest
import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.sessions.impl.data.repository.SessionNotesRepositoryImpl
import io.thernal.otto.features.sessions.impl.domain.model.SaidMessage
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupEffect
import io.thernal.otto.features.sessions.impl.presentation.view.group.notes.contract.GroupNotesIntent
import io.thernal.otto.features.sessions.impl.presentation.view.group.notes.contract.GroupNotesState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.group_notes_unread
import otto.features.sessions.impl.generated.resources.sessions_unanswered

class GroupNotesLogicTest {
    private val asked = mutableListOf<String?>()
    private val typed = mutableListOf<String?>()
    private var said: List<SaidMessage>? = listOf(message(id = "m1", text = "First.\nSecond.\nThird."))
    private var outcome: CommandOutcome = CommandOutcome.Done(output = null)

    private val sessionRepository = mock<SessionRepository> {
        everySuspend { said(any(), any(), any()) } calls { (_: String, _: String, after: String?) ->
            asked += after
            this@GroupNotesLogicTest.said ?: throw Failure(message = "unknown command")
        }
    }
    private val commandSharedRepository = mock<CommandSharedRepository> {
        everySuspend { run(any(), any(), any()) } calls { (_: String, name: CommandName, args: Map<String, String>) ->
            assertEquals(CommandName.AgentType to "s1", name to args["sessionId"])
            typed += args["text"]
            outcome
        }
    }
    private val sessionNotesRepository = SessionNotesRepositoryImpl()

    private fun logic() = GroupNotesLogic(
        macId = "m",
        sessionRepository = sessionRepository,
        commandSharedRepository = commandSharedRepository,
        sessionNotesRepository = sessionNotesRepository,
    )

    @Test
    fun `comments are kept by line and go as one message with the owner's words first`() = runTest {
        storeTest(GroupNotesState(), logic()) {
            choose()
            comment(line = 2, text = "three")
            comment(line = 0, text = "one")
            comment(line = 1, text = " ")
            assertEquals(listOf(0, 2), state.drafts.toList())

            send(GroupNotesIntent.TypeWords(text = "Before you go on"), GroupNotesIntent.SendAll)
            skipAll()
            assertEquals(
                listOf<String?>("Before you go on\n\nOn what you wrote:\n\n> First.\none\n\n> Third.\nthree"),
                typed,
            )
            assertEquals(setOf(0, 2), state.sent.toSet())
            assertEquals(Triple(emptyList(), "", false), Triple(state.drafts.toList(), state.words, state.isChoosing))
        }
    }

    @Test
    fun `one goes alone from its frame and the others stay with the owner's words`() = runTest {
        storeTest(GroupNotesState(), logic()) {
            choose()
            comment(line = 0, text = "one")
            send(GroupNotesIntent.TypeWords(text = "later"))
            send(GroupNotesIntent.Write(line = 1), GroupNotesIntent.Type(text = "two"))
            send(GroupNotesIntent.SendOne(line = 1))
            skipAll()

            assertEquals(listOf<String?>("On what you wrote:\n\n> Second.\ntwo"), typed)
            assertEquals(Triple(listOf(0), "later", null), Triple(state.drafts.toList(), state.words, state.writing))
            send(GroupNotesIntent.Write(line = 1))
            assertEquals(null, state.writing)
            finish()
        }
    }

    @Test
    fun `what the computer did not take stays a draft`() = runTest {
        outcome = CommandOutcome.Unanswered
        storeTest(GroupNotesState(), logic()) {
            choose()
            comment(line = 0, text = "one")
            send(GroupNotesIntent.SendAll)
            skip(2)
            expectEffect(GroupEffect.Failed(reason = Res.string.sessions_unanswered.ui()))
            assertEquals(listOf(0) to false, state.drafts.toList() to state.isSending)
            finish()
        }
    }

    @Test
    fun `a comment moves to the free line above or below with its text`() = runTest {
        storeTest(GroupNotesState(), logic()) {
            choose()
            comment(line = 1, text = "two")
            send(GroupNotesIntent.Write(line = 0), GroupNotesIntent.Type(text = "for the third"))
            send(GroupNotesIntent.Move(by = 1))
            assertEquals(2, state.writing)
            send(GroupNotesIntent.Move(by = 1))
            assertEquals(2, state.writing)
            assertEquals(mapOf(1 to "two", 2 to "for the third"), state.comments.toMap())
            finish()
        }
    }

    @Test
    fun `what is said meanwhile is read once its screen changed and older comments keep their lines`() = runTest {
        storeTest(GroupNotesState(), logic()) {
            choose()
            comment(line = 1, text = "two")
            advance(10_000)
            assertEquals(listOf<String?>(null), asked)

            said = listOf(message(id = "m2", text = "Fourth."))
            send(GroupNotesIntent.Drawn)
            advance(5_000)
            assertEquals(listOf(null, "m1"), asked)
            assertEquals(listOf("First.", "Second.", "Third.", "Fourth."), state.lines.map { line -> line.raw })
            assertEquals(listOf(1), state.drafts.toList())
            finish()
        }
    }

    @Test
    fun `a computer that cannot tell ends the choosing`() = runTest {
        said = null
        storeTest(GroupNotesState(), logic()) {
            send(GroupNotesIntent.Show(sessionId = "s1"), GroupNotesIntent.Choose)
            skip(3)
            expectEffect(GroupEffect.Failed(reason = Res.string.group_notes_unread.ui("unknown command")))
            assertEquals(false to false, state.isChoosing to state.isReading)
            skipAll()
        }
    }

    private fun StoreTest<GroupNotesState, GroupNotesIntent, GroupEffect>.choose() {
        send(GroupNotesIntent.Show(sessionId = "s1"), GroupNotesIntent.Choose)
        skipAll()
    }

    private fun StoreTest<GroupNotesState, GroupNotesIntent, GroupEffect>.comment(
        line: Int,
        text: String,
    ) {
        send(GroupNotesIntent.Write(line = line), GroupNotesIntent.Type(text = text), GroupNotesIntent.Keep)
        skipAll()
    }

    /** The reading goes on for as long as a line is to be chosen. */
    private fun StoreTest<GroupNotesState, GroupNotesIntent, GroupEffect>.finish() {
        if (state.isChoosing) {
            send(GroupNotesIntent.Choose)
        }
        skipAll()
    }

    private fun message(
        id: String,
        text: String,
    ) = SaidMessage(id = id, lines = replyLines(text))
}
