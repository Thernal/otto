package io.thernal.otto.features.sessions.impl.presentation.view.group

import io.thernal.otto.core.designsystem.components.ot.terminal.OT_TERMINAL_HISTORY
import io.thernal.otto.core.designsystem.components.ot.terminal.OT_TERMINAL_TEXT
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalFrame
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalHistory
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalTyped
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.logic.slice.Slice
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.observe
import io.thernal.otto.core.presentation.api.store.scope.observeWhileSubscribed
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.features.asks.api.domain.model.AskDecision
import io.thernal.otto.features.asks.api.domain.model.AskKind
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.otto.api.domain.repository.OttoSharedRepository
import io.thernal.otto.features.sessions.api.domain.model.AgentScreen
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.WaitingMark
import io.thernal.otto.features.sessions.api.domain.repository.WaitingMarkRepository
import io.thernal.otto.features.sessions.impl.domain.repository.LastScreenRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SessionNotesRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.domain.repository.TerminalTextRepository
import io.thernal.otto.features.sessions.impl.presentation.view.group.attach.GroupAttachLogic
import io.thernal.otto.features.sessions.impl.presentation.view.group.attach.contract.GroupAttachIntent
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupEffect
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupIntent
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupState
import io.thernal.otto.features.sessions.impl.presentation.view.group.mapper.asksSecret
import io.thernal.otto.features.sessions.impl.presentation.view.group.mapper.inGroup
import io.thernal.otto.features.sessions.impl.presentation.view.group.mapper.toGroupAnswers
import io.thernal.otto.features.sessions.impl.presentation.view.group.mapper.toGroupTab
import io.thernal.otto.features.sessions.impl.presentation.view.group.mapper.toStateKind
import io.thernal.otto.features.sessions.impl.presentation.view.group.mapper.toTerminalFrame
import io.thernal.otto.features.sessions.impl.presentation.view.group.mapper.withHeld
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupKey
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupOutbox
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupPlace
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupReply
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.SCROLL_MOST
import io.thernal.otto.features.sessions.impl.presentation.view.group.notes.GroupNotesLogic
import io.thernal.otto.features.sessions.impl.presentation.view.group.notes.contract.GroupNotesIntent
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.group_not_renamed
import otto.features.sessions.impl.generated.resources.group_notes_asked_first
import otto.features.sessions.impl.generated.resources.sessions_not_sent

/**
 * A project's agents, each its terminal — or, as [place] says, one session alone: the shown one's screen, which
 * its computer draws at the phone's size for as long as the page is shown and asked again every 10 seconds, with the
 * lines over it to scroll through here; what is typed there, in order, and the answers to its asks.
 */
@Suppress("LongParameterList", "TooManyFunctions") // Each repository its own, each intent a function.
internal class GroupLogic(
    private val place: GroupPlace,
    private val sessionRepository: SessionRepository,
    private val askSharedRepository: AskSharedRepository,
    private val commandSharedRepository: CommandSharedRepository,
    private val waitingMarkRepository: WaitingMarkRepository,
    private val terminalTextRepository: TerminalTextRepository,
    private val lastScreenRepository: LastScreenRepository,
    sessionNotesRepository: SessionNotesRepository,
    ottoSharedRepository: OttoSharedRepository,
) : Logic<GroupState, GroupIntent, GroupEffect> {
    private typealias Scope = StoreScope<GroupState, GroupEffect>

    private val attach = Slice(
        logic = GroupAttachLogic(
            macId = place.macId,
            ottoSharedRepository = ottoSharedRepository,
            commandSharedRepository = commandSharedRepository,
        ),
        get = GroupState::attach,
        set = { attach -> copy(attach = attach) },
        onEffect = { effect: GroupEffect -> emit(effect) },
    )

    private val notes = Slice(
        logic = GroupNotesLogic(
            macId = place.macId,
            sessionRepository = sessionRepository,
            commandSharedRepository = commandSharedRepository,
            sessionNotesRepository = sessionNotesRepository,
        ),
        get = GroupState::notes,
        set = { notes -> copy(notes = notes) },
        onEffect = { effect: GroupEffect -> emit(effect) },
    )

    /** The tab the owner chose; `null` until then. */
    private val chosen = MutableStateFlow(place.sessionId)

    /** The cells the phone has: before it is laid out those of the last terminal, so that the first frame is asked now. */
    private val size = MutableStateFlow(
        lastScreenRepository.size()?.let { (cols, rows) -> GroupIntent.Resize(cols = cols, rows = rows) },
    )

    /** The project shown; without one named, the first the place's session was seen in. */
    private var project: String? = place.project

    /** The agent whose terminal was seen since it was opened. */
    private var seen: String? = null
    private val outbox = GroupOutbox()

    /** Lines were scrolled and wait a moment for the next ones. */
    private var isScrolling = false

    /** The lines over each terminal's screen, as last given. */
    private val histories = mutableMapOf<String, OtTerminalHistory>()

    /** The terminal, and its width, whose lines were asked for since it was opened. */
    private var lookedBack: Pair<String, Int>? = null

    /** Those whose lines are on their way. */
    private val lookingBack = mutableSetOf<String>()

    /** Told already that what is on its way did not get there. */
    private var isFailureTold = false

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun Scope.onStart() {
        attach.attach(this)
        notes.attach(this)
        val group = combine(
            sessionRepository.sessions(),
            askSharedRepository.asks(),
            waitingMarkRepository.marks(),
            chosen,
        ) { sessions, asks, marks, pick ->
            val agents = agents(sessions = sessions, pick = pick)
            val agent = agents.firstOrNull { agent -> agent.id == pick }
                ?: agents.minByOrNull { agent -> agent.state.toStateKind().ordinal }
            val shown = agent?.id ?: pick.takeIf { project == null }
            // One that ended its turn stands at its prompt: its ask waits for words, which are typed there.
            val ask = asks.firstOrNull { open ->
                open.macId == place.macId && open.sessionId == shown && open.kind != AskKind.Text
            }
            GroupState(
                title = place.title.ifEmpty { agent?.projectName.orEmpty() },
                folder = agent?.folder,
                hasTerminal = agent?.isInTmux != false,
                tabs = agents.map { agent -> agent.toGroupTab(marks = marks) }.toImmutableList(),
                selected = shown,
                askId = ask?.id,
                answers = ask.toGroupAnswers(),
            )
        }
        observe(group) { next ->
            setState {
                copy(
                    title = next.title.ifEmpty { title },
                    folder = next.folder ?: folder,
                    hasTerminal = next.hasTerminal,
                    tabs = next.tabs,
                    selected = next.selected,
                    frame = frameOf(next.selected),
                    isStale = seen != next.selected,
                    isUnreached = isUnreached && selected == next.selected,
                    history = histories[next.selected],
                    isScrolledThere = isScrolledThere && selected == next.selected,
                    askId = next.askId,
                    answers = next.answers,
                )
            }
            notes.postIntent(GroupNotesIntent.Show(sessionId = next.selected))
        }
        observe(terminalTextRepository.size()) { kept -> setState { copy(textSize = kept ?: OT_TERMINAL_TEXT) } }
        val shown = group.map { next -> next.selected }.distinctUntilChanged().filterNotNull()
        val screens = shown.flatMapLatest { id -> sessionRepository.screen(macId = place.macId, sessionId = id) }
        observeWhileSubscribed(screens.filterNotNull()) { screen -> show(screen) }
        val watches = combine(shown, size.filterNotNull(), ::Pair).transformLatest { watched ->
            while (true) {
                emit(watched)
                delay(WatchEvery)
            }
        }
        observeWhileSubscribed(watches) { (id, size) -> watch(sessionId = id, size = size) }
        observeFinished(shown = shown)
    }

    override fun Scope.onIntent(intent: GroupIntent) {
        when (intent) {
            is GroupIntent.Select -> {
                chosen.value = intent.sessionId
                setState {
                    copy(
                        selected = intent.sessionId,
                        frame = frameOf(intent.sessionId),
                        isStale = seen != intent.sessionId,
                        isUnreached = false,
                        typed = outbox.typed(intent.sessionId),
                        history = histories[intent.sessionId],
                        isScrolledThere = isScrolledThere && selected == intent.sessionId,
                    )
                }
                notes.postIntent(GroupNotesIntent.Show(sessionId = intent.sessionId))
            }

            is GroupIntent.Rename -> rename(sessionId = intent.sessionId, name = intent.name)

            is GroupIntent.Press -> type(text = intent.key.sent)

            is GroupIntent.Type -> type(text = intent.text)

            is GroupIntent.Paste -> input(text = intent.text)

            is GroupIntent.AttachPhoto -> state.selected?.let { id ->
                attach.postIntent(GroupAttachIntent.Photo(sessionId = id, photo = intent.photo))
            }

            is GroupIntent.AttachFile -> state.selected?.let { id ->
                attach.postIntent(GroupAttachIntent.File(sessionId = id, file = intent.file))
            }

            is GroupIntent.Note -> note(intent = intent.intent)

            GroupIntent.HoldCtrl -> setState { copy(isCtrl = !isCtrl) }

            GroupIntent.HoldAlt -> setState { copy(isAlt = !isAlt) }

            is GroupIntent.LookBack -> state.selected?.let { id -> lookBack(sessionId = id, lines = intent.lines) }

            is GroupIntent.Scroll -> scroll(steps = intent.steps)

            GroupIntent.ScrollToEnd -> scroll(steps = state.frame?.back ?: 0)

            is GroupIntent.Resize -> {
                size.value = intent
                lastScreenRepository.keepSize(cols = intent.cols, rows = intent.rows)
                lookBackOnce()
            }

            is GroupIntent.ResizeText -> {
                setState { copy(textSize = intent.size) }
                launch { terminalTextRepository.setSize(intent.size) }
            }

            is GroupIntent.Answer -> answer(reply = intent.reply)
        }
    }

    /** Typed into a question's menu, a comment would answer it: it waits. */
    private fun Scope.note(intent: GroupNotesIntent) {
        val isSend = intent is GroupNotesIntent.SendOne || intent == GroupNotesIntent.SendAll
        if (isSend && state.isAsking) {
            emit(GroupEffect.Failed(reason = Res.string.group_notes_asked_first.ui()))
        } else {
            notes.postIntent(intent)
        }
    }

    /** What finished is looked at while its terminal is on the screen, not after: its row is no longer new. */
    private fun Scope.observeFinished(shown: Flow<String>) {
        val finished = combine(sessionRepository.sessions(), shown) { sessions, id ->
            sessions.firstOrNull { session -> session.macId == place.macId && session.id == id }
        }
            .distinctUntilChangedBy { session -> session?.id to session?.finishedAt }
        observeWhileSubscribed(flow = finished, stopTimeoutMillis = 0) { session ->
            if (session?.finishedAt != null) {
                waitingMarkRepository.mark(
                    mark = WaitingMark.Read,
                    sessions = listOf(session),
                    live = sessionRepository.sessions().first(),
                )
            }
        }
    }

    private fun agents(
        sessions: List<LiveSession>,
        pick: String?,
    ): List<LiveSession> {
        if (place.isAlone) {
            return emptyList()
        }
        val shown = project
            ?: sessions.firstOrNull { session -> session.macId == place.macId && session.id == pick }?.projectId
            ?: return emptyList()
        project = shown
        return sessions.inGroup(macId = place.macId, project = shown, shown = pick)
    }

    private fun Scope.show(screen: AgentScreen) {
        val before = lastScreenRepository.screen(screen.sessionId)
        lastScreenRepository.keep(screen)
        outbox.shown(
            sessionId = screen.sessionId,
            at = screen.at,
            hasMoved = before?.cursor != screen.cursor,
            by = before?.cursor?.let { from ->
                screen.cursor?.takeIf { to -> to.y == from.y }?.let { to -> to.x - from.x }
            },
        )
        if (screen.sessionId == state.selected) {
            if (seen != screen.sessionId) {
                lookedBack = null
            }
            seen = screen.sessionId
            val frame = screen.toTerminalFrame()
            // Together: what was typed leaves as the frame that holds it comes.
            setState { copy(frame = frame, isStale = false, isUnreached = false, typed = typedOver(frame)) }
            lookBackOnce()
            if (before?.text != screen.text) {
                notes.postIntent(GroupNotesIntent.Drawn)
            }
        }
    }

    /** Before the finger goes there, so that a swipe has the lines at once; anew for another width. */
    private fun Scope.lookBackOnce() {
        val sessionId = state.selected ?: return
        val cols = state.frame?.cols ?: return
        val opened = sessionId to cols
        if (!state.isStale && lookedBack != opened && size.value?.cols == cols) {
            lookedBack = opened
            lookBack(sessionId = sessionId, lines = OT_TERMINAL_HISTORY)
        }
    }

    /** One that does not come is asked for again by the next swipe. */
    private fun Scope.lookBack(
        sessionId: String,
        lines: Int,
    ) {
        if (!lookingBack.add(sessionId)) {
            return
        }
        launch {
            val past = safeCall {
                sessionRepository.screenPast(macId = place.macId, sessionId = sessionId, lines = lines)
            }
            lookingBack -= sessionId
            past.onSuccess { given ->
                given?.let { histories[sessionId] = OtTerminalHistory(text = it.text, cols = it.cols, lines = lines) }
                if (state.selected == sessionId) {
                    setState { copy(history = histories[sessionId], isScrolledThere = given == null) }
                }
            }
        }
    }

    private fun frameOf(sessionId: String?): OtTerminalFrame? {
        return sessionId?.let(lastScreenRepository::screen)?.toTerminalFrame()
    }

    /** What the keyboard wrote: its line feeds are Enters, each by itself; a held Ctrl or Alt goes with its first. */
    private fun Scope.type(text: String) {
        val held = text.withHeld(isCtrl = state.isCtrl, isAlt = state.isAlt)
        setState { copy(isCtrl = false, isAlt = false) }
        val lines = held.split('\n')
        lines.forEachIndexed { index, line ->
            input(text = line)
            if (index < lines.lastIndex) {
                input(text = GroupKey.Enter.sent)
            }
        }
    }

    private fun Scope.input(text: String) {
        val sessionId = state.selected
        if (sessionId == null || text.isEmpty()) {
            return
        }
        outbox.add(GroupOutbox.Item.Input(sessionId = sessionId, text = text))
        showTyped()
        sendOut()
    }

    private fun Scope.scroll(steps: Int) {
        val sessionId = state.selected ?: return
        var left = steps
        while (left != 0) {
            val next = left.coerceIn(-SCROLL_MOST, SCROLL_MOST)
            outbox.add(GroupOutbox.Item.Scroll(sessionId = sessionId, steps = next))
            left -= next
        }
        // They go together a few at a time, not each in a send of its own.
        if (!isScrolling) {
            isScrolling = true
            launch {
                delay(ScrollsEvery)
                isScrolling = false
                sendOut()
            }
        }
    }

    private fun Scope.showTyped() {
        setState { copy(typed = typedOver(frame)) }
    }

    private fun GroupState.typedOver(frame: OtTerminalFrame?): OtTerminalTyped {
        return if (frame?.asksSecret() == true) {
            OtTerminalTyped()
        } else {
            outbox.typed(selected)
        }
    }

    /** Sends all that may go now; each answer lets the next go. */
    private fun Scope.sendOut() {
        while (true) {
            val item = outbox.next() ?: return
            launch {
                val done = send(item)
                outbox.landed(item)
                if (done != null) {
                    sent(item = item, at = done.at)
                } else {
                    failed()
                }
                if (outbox.isLanded) {
                    isFailureTold = false
                }
                sendOut()
            }
        }
    }

    private fun Scope.sent(
        item: GroupOutbox.Item,
        at: Long?,
    ) {
        outbox.taken(item = item, at = at)
        showTyped()
        // What draws nothing anew, a key its program does not write, has no frame to leave with.
        launch {
            delay(ShowsWithin)
            outbox.forget(item)
            showTyped()
        }
    }

    /** What was typed after it is dropped: it would land in the wrong place. */
    private fun Scope.failed() {
        outbox.clear()
        showTyped()
        if (!isFailureTold) {
            isFailureTold = true
            emit(GroupEffect.Failed(reason = Res.string.sessions_not_sent.ui()))
        }
    }

    /** `null`: it did not get there. */
    private suspend fun send(item: GroupOutbox.Item): CommandOutcome.Done? {
        val (name, value) = when (item) {
            is GroupOutbox.Item.Input -> CommandName.AgentInput to (TEXT to item.text)
            is GroupOutbox.Item.Scroll -> CommandName.AgentScroll to (STEPS to item.steps.toString())
        }
        val outcome = safeCall {
            commandSharedRepository.run(
                macId = place.macId,
                name = name,
                args = mapOf(SESSION_ID to item.sessionId, value),
            )
        }
            .getOrNull()
        return outcome as? CommandOutcome.Done
    }

    /** Its tab has the new name once its computer says so. */
    private fun Scope.rename(
        sessionId: String,
        name: String,
    ) {
        launch {
            val outcome = safeCall {
                commandSharedRepository.run(
                    macId = place.macId,
                    name = CommandName.AgentRename,
                    args = mapOf(SESSION_ID to sessionId, NAME to name),
                )
            }
                .getOrNull()
            if (outcome !is CommandOutcome.Done) {
                emit(GroupEffect.Failed(reason = Res.string.group_not_renamed.ui()))
            }
        }
    }

    private fun Scope.answer(reply: GroupReply) {
        val askId = state.askId ?: return
        if (state.isSending) {
            return
        }
        setState { copy(isSending = true) }
        launch {
            val result = safeCall {
                when (reply) {
                    is GroupReply.Permit -> askSharedRepository.answer(
                        askId = askId,
                        decision = if (reply.isAllowed) {
                            AskDecision.Allow
                        } else {
                            AskDecision.Deny
                        },
                    )

                    is GroupReply.Choose -> askSharedRepository.choose(askId = askId, optionId = reply.optionId)
                }
            }
            setState { copy(isSending = false) }
            if (result.isFailure) {
                emit(GroupEffect.Failed(reason = Res.string.sessions_not_sent.ui()))
            }
        }
    }

    /** A watch that did not get through is told only while there is nothing to show: the next one follows. */
    private suspend fun Scope.watch(
        sessionId: String,
        size: GroupIntent.Resize,
    ) {
        val outcome = safeCall {
            commandSharedRepository.run(
                macId = place.macId,
                name = CommandName.ScreenWatch,
                args = mapOf(
                    SESSION_ID to sessionId,
                    COLS to size.cols.toString(),
                    ROWS to size.rows.toString(),
                    VIA to VIA_PHONE,
                ),
            )
        }
            .getOrNull()
        if (outcome !is CommandOutcome.Done && state.selected == sessionId && state.frame == null) {
            setState { copy(isUnreached = true) }
        }
    }
}

/** What is scrolled within this goes in one send. */
private val ScrollsEvery = 60.milliseconds

/** A watch is repeated this often; the computer stops writing 20 seconds after the last. */
private val WatchEvery = 10.seconds

/** A frame with what was typed is here within this after its computer took it, or none will be. */
private val ShowsWithin = 2.seconds
private const val SESSION_ID = "sessionId"
private const val TEXT = "text"
private const val STEPS = "steps"
private const val COLS = "cols"
private const val ROWS = "rows"
private const val NAME = "name"
private const val VIA = "via"
private const val VIA_PHONE = "phone"
