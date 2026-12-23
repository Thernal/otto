package io.thernal.otto.features.sessions.impl.presentation.view.chat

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
import io.thernal.otto.core.storage.api.data.SoundInput
import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.asks.api.domain.model.Ask
import io.thernal.otto.features.asks.api.domain.model.AskKind
import io.thernal.otto.features.asks.api.domain.model.AskQuestion
import io.thernal.otto.features.asks.api.domain.model.AskQuestionOption
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.otto.api.domain.model.OttoSharedFile
import io.thernal.otto.features.otto.api.domain.model.OttoSharedPhoto
import io.thernal.otto.features.otto.api.domain.repository.OttoSharedRepository
import io.thernal.otto.features.sessions.api.domain.model.AccountLimits
import io.thernal.otto.features.sessions.api.domain.model.AgentPoint
import io.thernal.otto.features.sessions.api.domain.model.AgentPointKind
import io.thernal.otto.features.sessions.api.domain.model.LimitWindow
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.api.domain.model.Speech
import io.thernal.otto.features.sessions.api.domain.model.WaitingMarks
import io.thernal.otto.features.sessions.api.domain.repository.WaitingMarkRepository
import io.thernal.otto.features.sessions.impl.data.repository.DraftRepositoryImpl
import io.thernal.otto.features.sessions.impl.domain.model.HistoryMessage
import io.thernal.otto.features.sessions.impl.domain.model.HistoryPage
import io.thernal.otto.features.sessions.impl.domain.model.HistoryRole
import io.thernal.otto.features.sessions.impl.domain.model.SlashCommand
import io.thernal.otto.features.sessions.impl.domain.model.SlashSource
import io.thernal.otto.features.sessions.impl.domain.repository.ReadingRepository
import io.thernal.otto.features.sessions.impl.domain.repository.RecordingRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SlashCommandRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SpeechRepository
import io.thernal.otto.features.sessions.impl.presentation.view.chat.agent.contract.AgentIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.attachments.contract.ChatAttachmentsIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatEffect
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.dictation.contract.DictationState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAccount
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatConfirm
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatDelivery
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

class ChatLogicTest {
    private val asks = MutableStateFlow(listOf(ask(RELEASE, FLAVORS)))
    private val askSharedRepository = mock<AskSharedRepository> {
        every { asks() } returns asks
        everySuspend { answerQuestions(any(), any()) } returns true
    }
    private val sessionRepository = mock<SessionRepository> {
        every { macs() } returns flowOf(emptyList())
        every { sessions() } returns flowOf(listOf(SESSION))
        every { accounts() } returns flowOf(emptyList())
        every { limits() } returns flowOf(emptyList())
        everySuspend { keptHistory(any(), any()) } returns null
    }
    private var slashAsked = 0
    private val slashCommandRepository = mock<SlashCommandRepository> {
        every { slashCommands(any(), any()) } calls {
            slashAsked++
            flowOf(
                listOf(
                    slashCommand(name = "compact", args = "[instructions]"),
                    slashCommand(name = "cost", args = null),
                ),
            )
        }
    }
    private val speechRepository = mock<SpeechRepository> {
        every { isAvailable } returns true
        every { input() } returns flowOf(SoundInput.Dictation)
    }
    private val recordingRepository = mock<RecordingRepository> {
        every { isAvailable } returns true
    }
    private val readingRepository = mock<ReadingRepository> {
        every { isAvailable } returns true
    }
    private val commandSharedRepository = mock<CommandSharedRepository> {
        everySuspend { run(any(), any(), any()) } returns CommandOutcome.Done(output = null)
    }
    private val draftRepository = DraftRepositoryImpl()
    private val waitingMarkRepository = mock<WaitingMarkRepository> {
        every { marks() } returns flowOf(WaitingMarks())
        everySuspend { mark(any(), any(), any()) } returns Unit
    }
    private var uploads = 0
    private val ottoSharedRepository = mock<OttoSharedRepository> {
        every { newUploadId() } calls { "upload${++uploads}" }
        everySuspend { uploadPhoto(any(), any()) } returns "photo1"
        every { uploadFile(any(), any(), any()) } returns flowOf(HALF, 1f)
        everySuspend { discardUpload(any(), any()) } returns Unit
    }

    @Test
    fun `a slash asks the session's commands once, and one chosen goes into the draft`() = runTest {
        asks.value = emptyList()
        storeTest(ChatState(), logic()) {
            skipAll()
            assertTrue(state.slash.commands.isEmpty(), "not asked before a slash is typed")
            send(ChatIntent.Draft(text = "/c"), ChatIntent.Draft(text = "/co"))
            skipAll()
            assertEquals(listOf("compact", "cost"), state.slash.commands.map { command -> command.name })
            assertEquals(1, slashAsked, "asked once")

            send(ChatIntent.Slash(name = "compact"))
            skipAll()
            assertEquals("/compact ", state.draft, "it takes instructions after it")
            send(ChatIntent.Slash(name = "cost"))
            skipAll()
            assertEquals("/cost", state.draft)
        }
    }

    @Test
    fun `what the phone kept of the conversation shows at once, the computer off`() = runTest {
        asks.value = emptyList()
        everySuspend { sessionRepository.keptHistory(MAC_ID, SESSION_ID) } returns HistoryPage(
            messages = listOf(
                HistoryMessage(id = "u1", role = HistoryRole.User, text = "Ship it.", at = SENT_AT - 60_000),
                HistoryMessage(id = "a1", role = HistoryRole.Assistant, text = "Shipped.", at = SENT_AT - 30_000),
            ),
            before = "u1",
        )
        storeTest(ChatState(), logic()) {
            skipAll()
            assertEquals(listOf("u1", "a1"), state.messages.map { message -> message.id })
            assertEquals("u1", state.before)
            assertEquals(true, state.isLoaded)
        }
    }

    @Test
    fun `photos and files go with the message once each is on the agent's computer`() = runTest {
        asks.value = emptyList()
        storeTest(ChatState(), logic()) {
            skipAll()
            send(
                ChatIntent.Attachments(ChatAttachmentsIntent.AddPhoto(photo = PHOTO)),
                ChatIntent.Attachments(ChatAttachmentsIntent.AddFile(file = LOG)),
            )
            skipAll()
            send(ChatIntent.Draft(text = "Look at these."), ChatIntent.Send)
            skipAll()

            assertEquals(emptyList(), state.attachments.items)
            assertEquals(listOf("shot.jpg", "build.log"), state.outgoing.single().files)
        }

        verifySuspend(VerifyMode.exactly(1)) {
            commandSharedRepository.run(
                macId = MAC_ID,
                name = CommandName.Send,
                args = mapOf("sessionId" to SESSION_ID, "text" to "Look at these.", "uploadIds" to "photo1,upload2"),
            )
        }
    }

    @Test
    fun `a message waits for a file still uploading, and a file taken off comes off the server`() = runTest {
        asks.value = emptyList()
        every { ottoSharedRepository.uploadFile(any(), any(), any()) } returns flow { awaitCancellation() }
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Attachments(ChatAttachmentsIntent.AddFile(file = LOG)), ChatIntent.Send)
            skipAll()
            assertEquals(emptyList(), state.outgoing)
            assertEquals(listOf(true), state.attachments.items.map { item -> item.uploadId == null })

            send(ChatIntent.Attachments(ChatAttachmentsIntent.Remove(id = "upload1")))
            skipAll()
            assertEquals(emptyList(), state.attachments.items)
        }

        verifySuspend(VerifyMode.exactly(1)) { ottoSharedRepository.discardUpload(MAC_ID, "upload1") }
    }

    @Test
    fun `a file over 20 MB or of no size is not put on the message`() = runTest {
        asks.value = emptyList()
        storeTest(ChatState(), logic()) {
            skipAll()
            send(
                ChatIntent.Attachments(ChatAttachmentsIntent.AddFile(file = file(size = 21L * 1024 * 1024))),
                ChatIntent.Attachments(ChatAttachmentsIntent.AddFile(file = file(size = null))),
            )
            skipAll()

            assertEquals(emptyList(), state.attachments.items)
        }
    }

    @Test
    fun `a message shows at once and is sent once the Mac typed it`() = runTest {
        asks.value = emptyList()
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Draft(text = "Push it. "), ChatIntent.Send)
            skipAll()

            assertEquals("", state.draft)
            assertEquals(
                listOf("Push it." to ChatDelivery.Sent),
                state.outgoing.map { sent -> sent.text to sent.delivery },
            )
        }

        verifySuspend(VerifyMode.exactly(1)) {
            commandSharedRepository.run(
                macId = MAC_ID,
                name = CommandName.Send,
                args = mapOf("sessionId" to SESSION_ID, "text" to "Push it."),
            )
        }
    }

    @Test
    fun `a message the session did not take can be sent again or edited`() = runTest {
        asks.value = emptyList()
        everySuspend { commandSharedRepository.run(any(), any(), any()) } returns
            CommandOutcome.Failed(error = "the session is working")
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Draft(text = "Push it."), ChatIntent.Send)
            skipAll()
            val id = state.outgoing.single().id
            assertEquals(ChatDelivery.Failed, state.outgoing.single().delivery)

            everySuspend { commandSharedRepository.run(any(), any(), any()) } returns CommandOutcome.Done(output = null)
            send(ChatIntent.Resend(id = id))
            skipAll()
            assertEquals(ChatDelivery.Sent, state.outgoing.single().delivery)
        }
    }

    @Test
    fun `a draft left in the chat is there when the chat is opened again and sending empties it`() = runTest {
        asks.value = emptyList()
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Draft(text = "Half a thought"))
            skipAll()
        }
        storeTest(ChatState(), logic()) {
            skipAll()
            assertEquals("Half a thought", state.draft)

            send(ChatIntent.Send)
            skipAll()
        }
        storeTest(ChatState(), logic()) {
            skipAll()
            assertEquals("", state.draft)
        }
    }

    @Test
    fun `a message edited goes back in the draft`() = runTest {
        asks.value = emptyList()
        everySuspend { commandSharedRepository.run(any(), any(), any()) } throws Failure(message = "offline")
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Draft(text = "Push it."), ChatIntent.Send)
            skipAll()
            send(ChatIntent.Draft(text = "and tag it"), ChatIntent.Edit(id = state.outgoing.single().id))
            skipAll()

            assertEquals("Push it. and tag it", state.draft)
            assertEquals(emptyList(), state.outgoing)
        }
    }

    @Test
    fun `a reply the Mac never took is not sent`() = runTest {
        asks.value = listOf(ask(kind = AskKind.Text))
        everySuspend { askSharedRepository.reply(any(), any()) } returns true
        everySuspend { askSharedRepository.isTaken(any()) } returns false
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Draft(text = "Go on."), ChatIntent.Send)
            skipAll()

            assertEquals(ChatDelivery.Failed, state.outgoing.single().delivery)
        }
    }

    @Test
    fun `a sent message comes off once the transcript holds it`() = runTest {
        asks.value = emptyList()
        everySuspend { sessionRepository.history(any(), any(), any()) } returns HistoryPage(
            messages = listOf(
                HistoryMessage(id = "u1", role = HistoryRole.User, text = "Push  it.", at = SENT_AT - 30_000),
            ),
            before = null,
        )
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Draft(text = "Push it."), ChatIntent.Send)
            skipAll()
            send(ChatIntent.Reload)
            skipAll()

            assertEquals(listOf("u1"), state.messages.map { message -> message.id })
            assertEquals(emptyList(), state.outgoing)
        }
    }

    @Test
    fun `a question asked alone is answered with the option taken`() = runTest {
        asks.value = listOf(ask(RELEASE))
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Option(id = "Only the branch"))
            skipAll()
        }

        verifySuspend(VerifyMode.exactly(1)) {
            askSharedRepository.answerQuestions(askId = ASK_ID, answers = listOf("Only the branch"))
        }
    }

    @Test
    fun `several questions are answered one by one and sent together`() = runTest {
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Option(id = "Tag it"))
            assertEquals(listOf("Tag it"), state.answers)

            send(ChatIntent.Pick(label = "prod"), ChatIntent.Pick(label = "dev"), ChatIntent.Next)
            skipAll()
        }

        verifySuspend(VerifyMode.exactly(1)) {
            askSharedRepository.answerQuestions(askId = ASK_ID, answers = listOf("Tag it", "dev, prod"))
        }
    }

    @Test
    fun `the composer answers the question asked now in the user's own words`() = runTest {
        asks.value = listOf(ask(RELEASE))
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Draft(text = "Tag it as v0.2.0 "), ChatIntent.Send)
            skipAll()

            assertEquals("", state.draft)
        }

        verifySuspend(VerifyMode.exactly(1)) {
            askSharedRepository.answerQuestions(askId = ASK_ID, answers = listOf("Tag it as v0.2.0"))
        }
    }

    @Test
    fun `an answer not sent comes off to be given again`() = runTest {
        asks.value = listOf(ask(RELEASE))
        everySuspend { askSharedRepository.answerQuestions(any(), any()) } throws Failure(message = "offline")
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Option(id = "Tag it"))
            skipAll()

            assertEquals(emptyList(), state.answers)
        }
    }

    @Test
    fun `a new ask starts its answers over`() = runTest {
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Option(id = "Tag it"))
            asks.value = listOf(ask(RELEASE, FLAVORS, id = "-other"))
            send()
            skipAll()

            assertEquals(emptyList(), state.answers)
        }
    }

    @Test
    fun `a spoken draft goes after what was typed and typing stops the listening`() = runTest {
        every { speechRepository.listen() } returns flow {
            emit(Speech(text = "then tag it", isFinal = false))
            awaitCancellation()
        }
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Draft(text = "Push it"), ChatIntent.Listen)
            skipAll()

            assertEquals("Push it then tag it", state.draft)
            assertEquals(DictationState.Listening(before = "Push it"), state.dictation)

            send(ChatIntent.Draft(text = "Push it then tag it now"))
            skipAll()

            assertEquals(DictationState.Idle, state.dictation)
            assertEquals("Push it then tag it now", state.draft)
        }
    }

    @Test
    fun `a choice of a stuck screen goes to its agent by command`() = runTest {
        sessions(SESSION.copy(state = SessionState.Stuck, point = point(AgentPointKind.Screen)))
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Option(id = "Use this server"))
            skipAll()
        }

        verifyRan(CommandName.AgentAnswer, "choice" to "Use this server")
    }

    @Test
    fun `words for a stuck screen are typed into it not answered to its ask`() = runTest {
        sessions(SESSION.copy(state = SessionState.Stuck, point = point(AgentPointKind.Screen)))
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Draft(text = "yes"), ChatIntent.Send)
            skipAll()

            assertEquals("", state.draft)
            assertEquals(emptyList(), state.outgoing)
        }

        verifyRan(CommandName.AgentType, "text" to "yes")
    }

    @Test
    fun `words for a stuck screen show while they go and the next follow them in order`() = runTest {
        asks.value = emptyList()
        sessions(SESSION.copy(state = SessionState.Stuck, point = point(AgentPointKind.Screen)))
        val gate = CompletableDeferred<Unit>()
        val texts = mutableListOf<String?>()
        everySuspend { commandSharedRepository.run(any(), any(), any()) } calls { call ->
            texts += call.arg<Map<String, String>>(2)["text"]
            gate.await()
            CommandOutcome.Done(output = null)
        }
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Draft(text = "yes"), ChatIntent.Send, ChatIntent.Draft(text = "2"), ChatIntent.Send)
            skipAll()
            assertEquals(listOf("yes", "2"), state.outgoing.map { sent -> sent.text })
            assertEquals(listOf<String?>("yes"), texts.filterNotNull())
            gate.complete(Unit)
            testScheduler.runCurrent()
            skipAll()

            assertEquals(listOf<String?>("yes", "2"), texts.filterNotNull())
            assertEquals(emptyList(), state.outgoing)
        }
    }

    @Test
    fun `Esc sends the screen its own keys`() = runTest {
        asks.value = emptyList()
        sessions(SESSION.copy(state = SessionState.Stuck, point = point(AgentPointKind.Screen)))
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Escape)
            skipAll()
        }

        verifyRan(CommandName.AgentKeys, "keys" to "Escape")
    }

    @Test
    fun `words for a permission with no ask answer its point and come back if refused`() = runTest {
        asks.value = emptyList()
        sessions(SESSION.copy(state = SessionState.Permission, point = point(AgentPointKind.Permission)))
        everySuspend { commandSharedRepository.run(any(), any(), any()) } returns
            CommandOutcome.Failed(error = "the point is gone")
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Draft(text = "Only the tests"), ChatIntent.Send)
            skipAll()

            assertEquals("Only the tests", state.draft)
        }

        verifyRan(CommandName.AgentAnswer, "text" to "Only the tests")
    }

    @Test
    fun `stop ends the agent's turn`() = runTest {
        asks.value = emptyList()
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Stop)
            skipAll()
        }

        verifySuspend(VerifyMode.exactly(1)) {
            commandSharedRepository.run(MAC_ID, CommandName.Interrupt, mapOf("sessionId" to SESSION_ID))
        }
    }

    @Test
    fun `closing asks first and leaves the chat once the computer closed it`() = runTest {
        asks.value = emptyList()
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Agent(AgentIntent.Ask(ChatConfirm.Close)))
            skipAll()
            assertEquals(ChatConfirm.Close, state.agentActions.confirm)
            verifySuspend(VerifyMode.exactly(0)) {
                commandSharedRepository.run(any(), CommandName.AgentClose, any())
            }

            send(ChatIntent.Agent(AgentIntent.Confirm))
            // First the state that says it is on its way.
            skip()
            expectEffect(ChatEffect.Closed)
            skipAll()
        }

        verifySuspend(VerifyMode.exactly(1)) {
            commandSharedRepository.run(MAC_ID, CommandName.AgentClose, mapOf("sessionId" to SESSION_ID))
        }
    }

    @Test
    fun `its work moves to another account of its computer, and the chat follows it`() = runTest {
        asks.value = emptyList()
        every { sessionRepository.macs() } returns flowOf(
            listOf(
                Mac(
                    id = MAC_ID,
                    name = "Home",
                    aliases = mapOf(SESSION.alias to SESSION.accountId, "client" to "b", "fresh" to "c"),
                    lastSeenAt = SENT_AT,
                ),
            ),
        )
        every { sessionRepository.limits() } returns flowOf(
            listOf(
                AccountLimits(
                    accountId = "b",
                    fiveHour = LimitWindow(usedPercentage = 40, resetsAt = SENT_AT),
                    sevenDay = null,
                    day = null,
                    updatedAt = SENT_AT,
                ),
            ),
        )
        val moved = CompletableDeferred<String>()
        everySuspend { sessionRepository.moveAgent(any(), any(), any()) } calls { moved.await() }
        storeTest(ChatState(), logic()) {
            skipAll()
            assertEquals(
                listOf(ChatAccount(name = "fresh", used = null), ChatAccount(name = "client", used = 40)),
                state.agent?.otherAccounts?.toList(),
            )

            send(ChatIntent.Agent(AgentIntent.Move(account = "client")))
            skipAll()
            assertEquals("client", state.agentActions.movingTo)
            // A second press moves nothing twice.
            send(ChatIntent.Agent(AgentIntent.Move(account = "fresh")))
            moved.complete("new")
            advance(millis = 0)
            expectEffect(ChatEffect.Moved(sessionId = "new"))
            skipAll()
            assertEquals(null, state.agentActions.movingTo)
        }

        verifySuspend(VerifyMode.exactly(1)) { sessionRepository.moveAgent(MAC_ID, SESSION_ID, "client") }
        verifySuspend(VerifyMode.exactly(0)) { sessionRepository.moveAgent(any(), any(), "fresh") }
    }

    @Test
    fun `a cleared agent's messages go and the newest page is read again`() = runTest {
        asks.value = emptyList()
        everySuspend { sessionRepository.history(any(), any(), any()) } returns HistoryPage(
            messages = listOf(HistoryMessage(id = "u1", role = HistoryRole.User, text = "Push it.", at = SENT_AT)),
            before = null,
        )
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Reload)
            skipAll()
            assertEquals(1, state.messages.size)
            everySuspend { sessionRepository.history(any(), any(), any()) } returns
                HistoryPage(messages = emptyList(), before = null)

            send(ChatIntent.Agent(AgentIntent.Ask(ChatConfirm.Clear)), ChatIntent.Agent(AgentIntent.Confirm))
            skipAll()

            assertEquals(emptyList(), state.messages)
        }
    }

    @Test
    fun `closing says what the folder holds and closes the agents it started only when chosen`() = runTest {
        asks.value = emptyList()
        everySuspend { commandSharedRepository.run(MAC_ID, CommandName.GitStatus, any()) } returns
            CommandOutcome.Done(output = "main · 2 changed")
        storeTest(ChatState(), logic()) {
            skipAll()
            send(ChatIntent.Agent(AgentIntent.Ask(ChatConfirm.Close)))
            skipAll()
            assertEquals("main · 2 changed", state.agentActions.gitStatus)

            send(
                ChatIntent.Agent(AgentIntent.ChooseChildren(isClosing = true)),
                ChatIntent.Agent(AgentIntent.Confirm),
            )
            skip()
            skip()
            expectEffect(ChatEffect.Closed)
            skipAll()
        }

        verifyRan(CommandName.AgentClose, "children" to "close")
    }

    private fun sessions(session: LiveSession) {
        every { sessionRepository.sessions() } returns flowOf(listOf(session))
    }

    private fun verifyRan(
        name: CommandName,
        argument: Pair<String, String>,
    ) {
        verifySuspend(VerifyMode.exactly(1)) {
            commandSharedRepository.run(MAC_ID, name, mapOf("sessionId" to SESSION_ID, argument))
        }
    }

    private fun logic(): ChatLogic {
        return ChatLogic(
            macId = MAC_ID,
            sessionId = SESSION_ID,
            sessionRepository = sessionRepository,
            draftRepository = draftRepository,
            commandSharedRepository = commandSharedRepository,
            askSharedRepository = askSharedRepository,
            waitingMarkRepository = waitingMarkRepository,
            speechRepository = speechRepository,
            slashCommandRepository = slashCommandRepository,
            recordingRepository = recordingRepository,
            readingRepository = readingRepository,
            ottoSharedRepository = ottoSharedRepository,
            clock = object : Clock {
                override fun now(): Instant {
                    return Instant.fromEpochMilliseconds(SENT_AT)
                }
            },
        )
    }
}

private fun file(size: Long?): OttoSharedFile {
    return OttoSharedFile(uri = "content://build.log", name = "build.log", mime = "text/plain", size = size)
}

private val LOG = file(size = 2_048)
private val PHOTO = OttoSharedPhoto(name = "shot.jpg", mime = "image/jpeg", bytes = byteArrayOf(1, 2, 3))
private const val HALF = 0.5f

private fun ask(
    vararg questions: AskQuestion,
    id: String = ASK_ID,
    kind: AskKind = AskKind.Question,
): Ask {
    return Ask(
        id = id,
        kind = kind,
        macId = MAC_ID,
        mac = "MacBook Pro",
        sessionId = SESSION_ID,
        accountId = "a1",
        alias = "personal",
        project = "otto",
        taskId = null,
        title = "Release",
        text = questions.joinToString(separator = "\n") { question -> question.question },
        options = emptyList(),
        questions = questions.toList(),
        createdAt = 0,
        expiresAt = 0,
    )
}

private fun question(
    question: String,
    isMultiSelect: Boolean,
    vararg labels: String,
): AskQuestion {
    return AskQuestion(
        question = question,
        header = null,
        options = labels.map { label -> AskQuestionOption(label = label, description = null) },
        isMultiSelect = isMultiSelect,
    )
}

private fun point(kind: AgentPointKind): AgentPoint {
    return AgentPoint(
        kind = kind,
        askId = null,
        command = null,
        excerpt = null,
        choices = emptyList(),
        escKeys = listOf("Escape"),
    )
}

private const val MAC_ID = "-mac"
private const val SESSION_ID = "s1"
private const val ASK_ID = "-ask"
private const val SENT_AT = 1_793_000_000_000L
private val RELEASE = question("Tag the release?", false, "Tag it", "Only the branch")
private val FLAVORS = question("Which flavors?", true, "dev", "prod")
private val SESSION = LiveSession(
    macId = MAC_ID,
    id = SESSION_ID,
    accountId = "a1",
    alias = "personal",
    project = "otto",
    cwd = "~/Projects/otto",
    state = SessionState.Asks,
    title = null,
    lastLine = null,
    model = null,
    context = null,
    isInTmux = true,
    updatedAt = 0,
)

private fun slashCommand(
    name: String,
    args: String?,
): SlashCommand {
    return SlashCommand(name = name, description = name, args = args, source = SlashSource.BuiltIn, isDialog = false)
}
