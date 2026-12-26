package io.thernal.otto.features.sessions.impl.presentation.view.group

import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode
import dev.mokkery.verifySuspend
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalFrame
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalHistory
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.core.protocol.reply.replyLines
import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.asks.api.domain.model.Ask
import io.thernal.otto.features.asks.api.domain.model.AskDecision
import io.thernal.otto.features.asks.api.domain.model.AskKind
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.otto.api.domain.model.OttoSharedFile
import io.thernal.otto.features.otto.api.domain.repository.OttoSharedRepository
import io.thernal.otto.features.sessions.api.domain.model.AgentScreen
import io.thernal.otto.features.sessions.api.domain.model.AgentScreenCursor
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.api.domain.model.WaitingMark
import io.thernal.otto.features.sessions.api.domain.model.WaitingMarks
import io.thernal.otto.features.sessions.api.domain.repository.WaitingMarkRepository
import io.thernal.otto.features.sessions.impl.data.repository.LastScreenRepositoryImpl
import io.thernal.otto.features.sessions.impl.data.repository.SessionNotesRepositoryImpl
import io.thernal.otto.features.sessions.impl.domain.model.SaidMessage
import io.thernal.otto.features.sessions.impl.domain.model.ScreenPast
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.domain.repository.TerminalTextRepository
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupEffect
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupIntent
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupState
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupKey
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupPlace
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupReply
import io.thernal.otto.features.sessions.impl.presentation.view.group.notes.contract.GroupNotesIntent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.group_notes_asked_first
import otto.features.sessions.impl.generated.resources.sessions_not_sent
import otto.features.sessions.impl.generated.resources.sessions_unanswered

class GroupLogicTest {
    private val asks = MutableStateFlow<List<Ask>>(emptyList())
    private val sessionRepository = mock<SessionRepository> {
        every { sessions() } returns flowOf(
            listOf(
                agent(id = "idle", state = SessionState.Idle),
                agent(id = "perm", state = SessionState.Permission),
                agent(id = "elsewhere", state = SessionState.Working, cwd = "~/Projects/web"),
            ),
        )
        every { screen(any(), any()) } returns flowOf(
            AgentScreen(
                macId = MAC_ID,
                sessionId = "perm",
                text = "Do you want to run this?",
                cols = 57,
                rows = 43,
                at = 0,
                cursor = AgentScreenCursor(x = 2, y = 0),
            ),
        )
    }

    init {
        everySuspend { sessionRepository.screenPast(any(), any(), any()) } calls { (_: String, _: String, lines: Int) ->
            ScreenPast(text = "$lines lines", cols = 57)
        }
    }

    private val askSharedRepository = mock<AskSharedRepository> {
        every { asks() } returns asks
        everySuspend { answer(any(), any()) } returns true
    }
    private val commandSharedRepository = mock<CommandSharedRepository> {
        everySuspend { run(any(), any(), any()) } returns CommandOutcome.Done(output = null)
    }

    private val terminalTextRepository = mock<TerminalTextRepository> {
        every { size() } returns flowOf(9f)
        everySuspend { setSize(any()) } returns Unit
    }

    private val lastScreenRepository = LastScreenRepositoryImpl()

    private val sessionNotesRepository = SessionNotesRepositoryImpl()

    private val waitingMarkRepository = mock<WaitingMarkRepository> {
        every { marks() } returns flowOf(WaitingMarks())
        everySuspend { mark(any(), any(), any()) } returns Unit
    }

    private val ottoSharedRepository = mock<OttoSharedRepository> {
        every { newUploadId() } returns "up-1"
        every { uploadFile(any(), any(), any()) } returns flowOf(0.5f, 1f)
        everySuspend { discardUpload(any(), any()) } returns Unit
    }

    private fun logic(
        first: String? = null,
        project: String? = FOLDER,
        isAlone: Boolean = false,
    ): GroupLogic {
        return GroupLogic(
            place = GroupPlace(macId = MAC_ID, sessionId = first, project = project, isAlone = isAlone),
            sessionRepository = sessionRepository,
            askSharedRepository = askSharedRepository,
            commandSharedRepository = commandSharedRepository,
            waitingMarkRepository = waitingMarkRepository,
            terminalTextRepository = terminalTextRepository,
            lastScreenRepository = lastScreenRepository,
            sessionNotesRepository = sessionNotesRepository,
            ottoSharedRepository = ottoSharedRepository,
        )
    }

    @Test
    fun `the project's agents are its tabs by name, the one that most needs the owner shown`() = runTest {
        storeTest(GroupState(), logic()) {
            val shown = subscribe()
            send(GroupIntent.Resize(cols = 57, rows = 43))
            skipAll()

            assertEquals(listOf("idle", "perm"), state.tabs.map { tab -> tab.sessionId })
            assertEquals(OtStateKind.Perm, state.tabs.last().state)
            assertEquals("perm", state.selected)
            assertEquals("Do you want to run this?" to false, state.frame?.text to state.isStale)
            assertEquals(OtTerminalFrame.Cursor(x = 2, y = 0), state.frame?.cursor)
            assertEquals(9f, state.textSize)
            verifySuspend(VerifyMode.exactly(1)) {
                commandSharedRepository.run(
                    macId = MAC_ID,
                    name = CommandName.ScreenWatch,
                    args = mapOf("sessionId" to "perm", "cols" to "57", "rows" to "43", "via" to "phone"),
                )
            }
            shown.cancel()
        }
    }

    @Test
    fun `a session alone, no agent of any folder, is watched and typed into`() = runTest {
        asks.value = listOf(permission(sessionId = "otto"))
        storeTest(GroupState(), logic(first = "otto", project = null, isAlone = true)) {
            val shown = subscribe()
            send(GroupIntent.Resize(cols = 57, rows = 43))
            send(GroupIntent.Type(text = "hi"))
            skipAll()

            assertEquals("otto" to emptyList(), state.selected to state.tabs.toList())
            assertEquals(2, state.answers.size)
            verifySuspend(VerifyMode.exactly(1)) {
                commandSharedRepository.run(
                    macId = MAC_ID,
                    name = CommandName.AgentInput,
                    args = mapOf("sessionId" to "otto", "text" to "hi"),
                )
            }
            shown.cancel()
        }
    }

    @Test
    fun `an agent named alone is shown among its project's, one that works for another too`() = runTest {
        val child = agent(id = "child", state = SessionState.Working).copy(parentId = "idle")
        val outside = agent(id = "plain", state = SessionState.Idle).copy(isInTmux = false)
        every { sessionRepository.sessions() } returns flowOf(
            listOf(agent(id = "idle", state = SessionState.Idle), child, outside),
        )
        storeTest(GroupState(), logic(first = "child", project = null)) {
            skipAll()
            assertEquals("child" to listOf("child", "idle", "plain"), state.selected to state.tabs.map { it.sessionId })
            assertEquals(Triple("otto", FOLDER, true), Triple(state.title, state.folder, state.hasTerminal))

            send(GroupIntent.Select(sessionId = "plain"))
            skipAll()
            assertEquals("plain" to false, state.selected to state.hasTerminal)
        }
    }

    @Test
    fun `an agent that finished is looked at while its terminal is on the screen`() = runTest {
        val finished = agent(id = "done", state = SessionState.Done).copy(finishedAt = 5)
        every { sessionRepository.sessions() } returns flowOf(listOf(finished))
        storeTest(GroupState(), logic(first = "done")) {
            skipAll()
            verifySuspend(VerifyMode.not) { waitingMarkRepository.mark(any(), any(), any()) }

            val shown = subscribe()
            skipAll()
            verifySuspend(VerifyMode.exactly(1)) {
                waitingMarkRepository.mark(
                    mark = WaitingMark.Read,
                    sessions = listOf(finished),
                    live = listOf(finished),
                )
            }
            shown.cancel()
        }
    }

    @Test
    fun `comments go to one that says it waits for the owner at its prompt`() = runTest {
        val says = agent(id = "says", state = SessionState.Asks).copy(isAtPrompt = true)
        every { sessionRepository.sessions() } returns flowOf(listOf(says))
        asks.value = listOf(permission(sessionId = "says").copy(kind = AskKind.Text))
        everySuspend { sessionRepository.said(any(), any(), any()) } returns listOf(
            SaidMessage(id = "m1", lines = replyLines("First.")),
        )
        storeTest(GroupState(), logic(first = "says")) {
            skipAll()
            send(GroupIntent.Note(GroupNotesIntent.Choose))
            advance(100)
            send(GroupIntent.Note(GroupNotesIntent.Write(line = 0)))
            send(GroupIntent.Note(GroupNotesIntent.Type(text = "Why?")))
            send(GroupIntent.Note(GroupNotesIntent.SendOne(line = 0)))
            skipAll()
            verifySuspend { commandSharedRepository.run(any(), CommandName.AgentType, any()) }
        }
    }

    @Test
    fun `comments wait while the agent asks and stay with the agent they are for`() = runTest {
        everySuspend { sessionRepository.said(any(), any(), any()) } returns listOf(
            SaidMessage(id = "m1", lines = replyLines("First.\nSecond.")),
        )
        storeTest(GroupState(), logic(first = "perm")) {
            skipAll()
            send(GroupIntent.Note(GroupNotesIntent.Choose))
            advance(100)
            send(GroupIntent.Note(GroupNotesIntent.Write(line = 1)))
            send(GroupIntent.Note(GroupNotesIntent.Type(text = "Why?")))
            send(GroupIntent.Note(GroupNotesIntent.Keep))
            skipAll()
            assertEquals(listOf(1), state.notes.drafts.toList())

            send(GroupIntent.Note(GroupNotesIntent.SendAll))
            expectEffect(GroupEffect.Failed(reason = Res.string.group_notes_asked_first.ui()))
            verifySuspend(VerifyMode.not) { commandSharedRepository.run(any(), CommandName.AgentType, any()) }

            send(GroupIntent.Select(sessionId = "idle"))
            skipAll()
            assertEquals(emptyList(), state.notes.drafts.toList())
            assertEquals(false, state.notes.isChoosing)

            send(GroupIntent.Select(sessionId = "perm"))
            skipAll()
            assertEquals(listOf(1), state.notes.drafts.toList())
        }
    }

    @Test
    fun `a key goes to the shown agent by its name`() = runTest {
        storeTest(GroupState(), logic(first = "idle")) {
            skipAll()
            send(GroupIntent.Press(key = GroupKey.Interrupt))
            skipAll()

            verifySuspend(VerifyMode.exactly(1)) {
                commandSharedRepository.run(
                    macId = MAC_ID,
                    name = CommandName.AgentInput,
                    args = mapOf("sessionId" to "idle", "text" to "\u0003"),
                )
            }
        }
    }

    @Test
    fun `what is typed goes at once and in order, an Enter by itself after all before it`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val texts = mutableListOf<String?>()
        everySuspend { commandSharedRepository.run(any(), any(), any()) } calls { call ->
            texts += call.arg<Map<String, String>>(2)["text"]
            gate.await()
            CommandOutcome.Done(output = null)
        }
        storeTest(GroupState(), logic(first = "idle")) {
            skipAll()
            listOf("l", "s", " -la", "\n", "x").forEach { text -> send(GroupIntent.Type(text = text)) }
            assertEquals("x", state.typed.text)
            testScheduler.runCurrent()
            assertEquals(listOf<String?>("l", "s", " -la"), texts)
            gate.complete(Unit)
            testScheduler.advanceTimeBy(3.seconds)
            skipAll()

            assertEquals(listOf<String?>("l", "s", " -la", "\r", "x"), texts)
            assertEquals("", state.typed.text)
        }
    }

    @Test
    fun `keys that do not get there are told of once`() = runTest {
        val gate = CompletableDeferred<Unit>()
        everySuspend { commandSharedRepository.run(any(), any(), any()) } calls {
            gate.await()
            CommandOutcome.Unanswered
        }
        storeTest(GroupState(), logic(first = "idle")) {
            skipAll()
            listOf("a", "b", "c").forEach { text -> send(GroupIntent.Type(text = text)) }
            testScheduler.runCurrent()
            assertEquals("abc", state.typed.text)
            skipAll()
            gate.complete(Unit)
            testScheduler.runCurrent()

            // One state, the letters gone, and one word of it.
            assertEquals("", nextState().typed.text)
            expectEffect(GroupEffect.Failed(reason = Res.string.sessions_not_sent.ui()))
            expectNoItems()
        }
    }

    @Test
    fun `a letter stays on the screen until the frame that holds it`() = runTest {
        fun screen(
            at: Long,
            x: Int,
        ) = AgentScreen(
            macId = MAC_ID,
            sessionId = "idle",
            text = "❯",
            cols = 57,
            rows = 43,
            at = at,
            cursor = AgentScreenCursor(x = x, y = 0),
        )
        val screens = MutableStateFlow(screen(at = 10, x = 2))
        every { sessionRepository.screen(any(), any()) } returns screens
        everySuspend { commandSharedRepository.run(any(), any(), any()) } returns
            CommandOutcome.Done(output = null, at = 100)
        storeTest(GroupState(), logic(first = "idle")) {
            val shown = subscribe()
            skipAll()
            send(GroupIntent.Type(text = "a"))
            testScheduler.advanceTimeBy(1.seconds)
            skipAll()
            assertEquals("a", state.typed.text)

            screens.value = screen(at = 140, x = 3)
            testScheduler.runCurrent()
            skipAll()
            assertEquals("", state.typed.text)
            assertEquals(3, state.frame?.cursor?.x)
            shown.cancel()
        }
    }

    @Test
    fun `a terminal seen before shows at once, as an earlier look, and is asked for in the size it had`() = runTest {
        lastScreenRepository.keep(
            AgentScreen(macId = MAC_ID, sessionId = "idle", text = "before", cols = 57, rows = 43, at = 1),
        )
        lastScreenRepository.keepSize(cols = 57, rows = 43)
        every { sessionRepository.screen(any(), any()) } returns flowOf(null)
        storeTest(GroupState(), logic(first = "idle")) {
            val shown = subscribe()
            skipAll()
            assertEquals("before" to true, state.frame?.text to state.isStale)
            verifySuspend(VerifyMode.exactly(1)) {
                commandSharedRepository.run(
                    macId = MAC_ID,
                    name = CommandName.ScreenWatch,
                    args = mapOf("sessionId" to "idle", "cols" to "57", "rows" to "43", "via" to "phone"),
                )
            }
            shown.cancel()
        }
    }

    @Test
    fun `a file goes up and into the shown agent's prompt`() = runTest {
        storeTest(GroupState(), logic(first = "idle")) {
            skipAll()
            send(
                GroupIntent.AttachFile(file = OttoSharedFile(uri = "u", name = "a.log", mime = "text/plain", size = 9)),
            )
            testScheduler.runCurrent()
            skipAll()

            assertEquals(null, state.attach.name)
            verifySuspend(VerifyMode.exactly(1)) {
                commandSharedRepository.run(
                    macId = MAC_ID,
                    name = CommandName.AgentAttach,
                    args = mapOf("sessionId" to "idle", "uploadIds" to "up-1"),
                )
            }
            verifySuspend(VerifyMode.not) { ottoSharedRepository.discardUpload(any(), any()) }
        }
    }

    @Test
    fun `a file its computer did not take is told of and taken back`() = runTest {
        everySuspend { commandSharedRepository.run(any(), any(), any()) } returns CommandOutcome.Unanswered
        storeTest(GroupState(), logic(first = "idle")) {
            skipAll()
            send(
                GroupIntent.AttachFile(file = OttoSharedFile(uri = "u", name = "a.log", mime = "text/plain", size = 9)),
            )
            testScheduler.runCurrent()

            skip(4)
            expectEffect(GroupEffect.Failed(reason = Res.string.sessions_unanswered.ui()))
            verifySuspend { ottoSharedRepository.discardUpload(macId = MAC_ID, id = "up-1") }
        }
    }

    @Test
    fun `Ctrl is held for one character`() = runTest {
        storeTest(GroupState(), logic(first = "idle")) {
            skipAll()
            send(GroupIntent.HoldCtrl)
            assertEquals(true, state.isCtrl)
            send(GroupIntent.Type(text = "r"))
            skipAll()

            assertEquals(false, state.isCtrl)
            verifySuspend(VerifyMode.exactly(1)) {
                commandSharedRepository.run(
                    macId = MAC_ID,
                    name = CommandName.AgentInput,
                    args = mapOf("sessionId" to "idle", "text" to "\u0012"),
                )
            }
        }
    }

    @Test
    fun `a tab's new name goes to its computer`() = runTest {
        storeTest(GroupState(), logic(first = "idle")) {
            skipAll()
            send(GroupIntent.Rename(sessionId = "idle", name = "Search"))
            skipAll()

            verifySuspend(VerifyMode.exactly(1)) {
                commandSharedRepository.run(
                    macId = MAC_ID,
                    name = CommandName.AgentRename,
                    args = mapOf("sessionId" to "idle", "name" to "Search"),
                )
            }
        }
    }

    @Test
    fun `swipes join into one turn of the wheel`() = runTest {
        storeTest(GroupState(), logic(first = "idle")) {
            skipAll()
            send(GroupIntent.Scroll(steps = -1))
            send(GroupIntent.Scroll(steps = -1))
            advance(100)
            skipAll()

            verifySuspend(VerifyMode.exactly(1)) {
                commandSharedRepository.run(
                    macId = MAC_ID,
                    name = CommandName.AgentScroll,
                    args = mapOf("sessionId" to "idle", "steps" to "-2"),
                )
            }
        }
    }

    @Test
    fun `the lines over an opened terminal come with it, and more when a swipe asks`() = runTest {
        storeTest(GroupState(), logic()) {
            val shown = subscribe()
            send(GroupIntent.Resize(cols = 57, rows = 43))
            skipAll()
            assertEquals(OtTerminalHistory(text = "600 lines", cols = 57, lines = 600), state.history)

            send(GroupIntent.LookBack(lines = 2000))
            skipAll()
            assertEquals("2000 lines", state.history?.text)
            assertEquals(false, state.isScrolledThere)

            send(GroupIntent.Select(sessionId = "idle"))
            skipAll()
            assertEquals(null, state.history)
            shown.cancel()
        }
    }

    @Test
    fun `a program that gives no lines scrolls at its computer, and one not heard of is asked again`() = runTest {
        var isHeard = false
        everySuspend { sessionRepository.screenPast(any(), any(), any()) } calls {
            if (!isHeard) {
                throw Failure(message = "The computer did not answer")
            }
            null
        }
        storeTest(GroupState(), logic()) {
            val shown = subscribe()
            send(GroupIntent.Resize(cols = 57, rows = 43))
            skipAll()
            assertEquals(null to false, state.history to state.isScrolledThere)

            isHeard = true
            send(GroupIntent.LookBack(lines = 600))
            skipAll()
            assertEquals(true, state.isScrolledThere)
            shown.cancel()
        }
    }

    @Test
    fun `a permission the shown agent asks is answered from the bar`() = runTest {
        asks.value = listOf(permission(sessionId = "perm"))

        storeTest(GroupState(), logic()) {
            skipAll()
            assertEquals<List<GroupReply>>(
                listOf(GroupReply.Permit(isAllowed = false), GroupReply.Permit(isAllowed = true)),
                state.answers,
            )

            send(GroupIntent.Answer(reply = GroupReply.Permit(isAllowed = true)))
            skipAll()

            verifySuspend(
                VerifyMode.exactly(1),
            ) { askSharedRepository.answer(askId = "q", decision = AskDecision.Allow) }
        }
    }
}

private const val MAC_ID = "mac"
private const val FOLDER = "~/Projects/otto"

private fun agent(
    id: String,
    state: SessionState,
    cwd: String = FOLDER,
): LiveSession {
    return LiveSession(
        macId = MAC_ID,
        id = id,
        accountId = "a1",
        alias = "personal",
        project = "otto",
        cwd = cwd,
        state = state,
        title = null,
        lastLine = null,
        model = null,
        context = null,
        isInTmux = true,
        updatedAt = 0,
        name = id,
    )
}

private fun permission(sessionId: String): Ask {
    return Ask(
        id = "q",
        kind = AskKind.Permission,
        macId = MAC_ID,
        mac = "Quiet Heron",
        sessionId = sessionId,
        accountId = "a1",
        alias = "personal",
        project = "otto",
        taskId = null,
        title = "Run cargo test?",
        text = "Bash: cargo test",
        options = emptyList(),
        questions = emptyList(),
        createdAt = 0,
        expiresAt = Long.MAX_VALUE,
    )
}
