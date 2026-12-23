package io.thernal.otto.features.sessions.impl.presentation.view.chat

import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.logic.slice.Slice
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.observe
import io.thernal.otto.core.presentation.api.store.scope.observeWhileSubscribed
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.core.storage.api.data.SoundInput
import io.thernal.otto.features.asks.api.domain.repository.AskSharedRepository
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.otto.api.domain.repository.OttoSharedRepository
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.api.domain.model.WaitingMark
import io.thernal.otto.features.sessions.api.domain.repository.WaitingMarkRepository
import io.thernal.otto.features.sessions.impl.domain.repository.DraftRepository
import io.thernal.otto.features.sessions.impl.domain.repository.ReadingRepository
import io.thernal.otto.features.sessions.impl.domain.repository.RecordingRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SlashCommandRepository
import io.thernal.otto.features.sessions.impl.domain.repository.SpeechRepository
import io.thernal.otto.features.sessions.impl.presentation.view.chat.agent.AgentLogic
import io.thernal.otto.features.sessions.impl.presentation.view.chat.agent.contract.AgentEffect
import io.thernal.otto.features.sessions.impl.presentation.view.chat.attachments.ChatAttachmentsLogic
import io.thernal.otto.features.sessions.impl.presentation.view.chat.attachments.contract.ChatAttachmentsEffect
import io.thernal.otto.features.sessions.impl.presentation.view.chat.attachments.contract.ChatAttachmentsIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatEffect
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.dictation.DictationLogic
import io.thernal.otto.features.sessions.impl.presentation.view.chat.dictation.contract.DictationEffect
import io.thernal.otto.features.sessions.impl.presentation.view.chat.dictation.contract.DictationIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.isAnsweredByAsk
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.notShownIn
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatAgent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatAsk
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatError
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatMessageItems
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatPhase
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toChatPoint
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toOtherAccounts
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toOutgoing
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.withNewest
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAsk
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAskKind
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAttachment
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatDelivery
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatOutgoing
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatPhase
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatReport
import io.thernal.otto.features.sessions.impl.presentation.view.chat.reading.ReadingLogic
import io.thernal.otto.features.sessions.impl.presentation.view.chat.reading.contract.ReadingEffect
import io.thernal.otto.features.sessions.impl.presentation.view.chat.reading.contract.ReadingIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.recording.RecordingLogic
import io.thernal.otto.features.sessions.impl.presentation.view.chat.recording.contract.RecordingEffect
import io.thernal.otto.features.sessions.impl.presentation.view.chat.recording.contract.RecordingIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.slash.SlashLogic
import io.thernal.otto.features.sessions.impl.presentation.view.chat.slash.contract.SlashEffect
import io.thernal.otto.features.sessions.impl.presentation.view.chat.slash.contract.SlashIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.slash.contract.SlashState
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_ask_gone
import otto.features.sessions.impl.generated.resources.chat_attach_waiting
import otto.features.sessions.impl.generated.resources.chat_not_heard
import otto.features.sessions.impl.generated.resources.chat_not_read
import otto.features.sessions.impl.generated.resources.chat_not_taken
import otto.features.sessions.impl.generated.resources.chat_not_written
import otto.features.sessions.impl.generated.resources.chat_nothing_heard
import otto.features.sessions.impl.generated.resources.sessions_not_sent
import otto.features.sessions.impl.generated.resources.sessions_unanswered

/**
 * The session as its Mac reports it, and its messages from the transcript: the newest page is read again a moment
 * after the session last changed, while the screen is shown. What the session waits for is answered here too: a
 * question's answers are kept one by one and sent with the last, and the composer's text replies to a stopped
 * session or answers the question asked now in the user's own words. A message sent shows in the thread at once
 * and says where it is until the transcript holds it; one that did not go can be sent again or edited. The draft
 * can be spoken ([DictationLogic]): typing in it or sending it stops the listening; a long one can be recorded for the
 * Mac to write down ([RecordingLogic]). The draft outlives the screen ([DraftRepository]). Claude's messages can be read aloud by the Mac ([ReadingLogic]). A point
 * with no open ask is answered by command, and a stuck screen is typed into. Clearing and closing the agent are
 * [AgentLogic]'s.
 */
@Suppress("LongParameterList", "TooManyFunctions") // The thread, the composer and what answers a point, one screen's.
internal class ChatLogic(
    private val macId: String,
    private val sessionId: String,
    private val sessionRepository: SessionRepository,
    private val draftRepository: DraftRepository,
    private val commandSharedRepository: CommandSharedRepository,
    private val askSharedRepository: AskSharedRepository,
    private val waitingMarkRepository: WaitingMarkRepository,
    private val speechRepository: SpeechRepository,
    slashCommandRepository: SlashCommandRepository,
    recordingRepository: RecordingRepository,
    ottoSharedRepository: OttoSharedRepository,
    readingRepository: ReadingRepository,
    private val timeZone: () -> TimeZone = TimeZone::currentSystemDefault,
    private val clock: Clock = Clock.System,
) : Logic<ChatState, ChatIntent, ChatEffect> {
    private typealias Scope = StoreScope<ChatState, ChatEffect>

    private val dictation = Slice(
        logic = DictationLogic(speechRepository = speechRepository),
        get = ChatState::dictation,
        set = { dictation -> copy(dictation = dictation) },
        onEffect = { effect: DictationEffect ->
            when (effect) {
                is DictationEffect.Heard -> setState { copy(draft = effect.draft) }
                DictationEffect.NothingHeard -> emit(ChatEffect.Message(Res.string.chat_nothing_heard.ui()))
                is DictationEffect.Failed -> emit(ChatEffect.Message(Res.string.chat_not_heard.ui(effect.reason)))
            }
        },
    )

    private val slash = Slice<ChatState, ChatEffect, SlashState, SlashIntent, SlashEffect>(
        logic = SlashLogic(macId = macId, sessionId = sessionId, slashCommandRepository = slashCommandRepository),
        get = ChatState::slash,
        set = { slash -> copy(slash = slash) },
        onEffect = { effect: SlashEffect ->
            when (effect) {
                is SlashEffect.Chosen -> setState { copy(draft = effect.draft) }
            }
        },
    )

    private val recording = Slice(
        logic = RecordingLogic(macId = macId, sessionId = sessionId, recordingRepository = recordingRepository),
        get = ChatState::recording,
        set = { recording -> copy(recording = recording) },
        onEffect = { effect: RecordingEffect ->
            when (effect) {
                is RecordingEffect.Written -> setState { copy(draft = effect.draft) }
                is RecordingEffect.Failed -> emit(ChatEffect.Message(Res.string.chat_not_written.ui(effect.reason)))
            }
        },
    )

    private val reading = Slice(
        logic = ReadingLogic(macId = macId, sessionId = sessionId, readingRepository = readingRepository),
        get = ChatState::reading,
        set = { reading -> copy(reading = reading) },
        onEffect = { effect: ReadingEffect ->
            when (effect) {
                is ReadingEffect.Failed -> emit(ChatEffect.Message(Res.string.chat_not_read.ui(effect.reason)))
            }
        },
    )

    private val agent = Slice(
        logic = AgentLogic(
            macId = macId,
            sessionId = sessionId,
            sessionRepository = sessionRepository,
            commandSharedRepository = commandSharedRepository,
        ),
        get = ChatState::agentActions,
        set = { agentActions -> copy(agentActions = agentActions) },
        onEffect = { effect: AgentEffect ->
            when (effect) {
                AgentEffect.Cleared -> startOver()
                AgentEffect.Closed -> emit(ChatEffect.Closed)
                is AgentEffect.Moved -> emit(ChatEffect.Moved(effect.sessionId))
                is AgentEffect.Failed -> emit(ChatEffect.Message(effect.reason))
            }
        },
    )

    private val attachments = Slice(
        logic = ChatAttachmentsLogic(macId = macId, ottoSharedRepository = ottoSharedRepository),
        get = ChatState::attachments,
        set = { attachments -> copy(attachments = attachments) },
        onEffect = { effect: ChatAttachmentsEffect ->
            when (effect) {
                is ChatAttachmentsEffect.Refused -> emit(ChatEffect.Message(effect.reason))
            }
        },
    )

    /** What is typed into the terminal goes one after another. */
    private val typing = Mutex()
    private var typings = 0

    @OptIn(FlowPreview::class)
    override fun Scope.onStart() {
        agent.attach(this)
        dictation.attach(this)
        recording.attach(this)
        reading.attach(this)
        slash.attach(this)
        attachments.attach(this)
        keepDraft()
        launch { showKept() }
        observe(speechRepository.input()) { input ->
            setState { copy(isRecordingChosen = input == SoundInput.Recording) }
        }
        val session = session()
        val reported = combine(
            sessionRepository.sessions(),
            sessionRepository.accounts(),
            sessionRepository.macs(),
            sessionRepository.limits(),
            ::ChatReport,
        )
        observe(reported) { report -> showReport(report) }
        val changes = session.map { live -> live?.updatedAt }.distinctUntilChanged().debounce(RefreshDelay)
        observeWhileSubscribed(changes) { loadNewest() }
        // A finished turn is looked at while its chat is on the screen, not after: its row is no longer new.
        val finished = session.distinctUntilChangedBy { live -> live?.finishedAt }
        observeWhileSubscribed(flow = finished, stopTimeoutMillis = 0) { live ->
            if (live?.finishedAt != null) {
                waitingMarkRepository.mark(
                    mark = WaitingMark.Read,
                    sessions = listOf(live),
                    live = sessionRepository.sessions().first(),
                )
            }
        }
        observe(ask()) { ask ->
            setState {
                if (ask?.id == this.ask?.id) {
                    copy(ask = ask)
                } else {
                    copy(ask = ask, answers = persistentListOf(), picked = persistentSetOf())
                }
            }
        }
    }

    private fun Scope.showReport(report: ChatReport) {
        val live = report.sessions.firstOrNull { session -> session.isThis() }
        setState {
            if (live == null) {
                copy(phase = ChatPhase.Gone)
            } else {
                val mac = report.macs.firstOrNull { mac -> mac.id == live.macId }
                copy(
                    agent = live.toChatAgent(sessions = report.sessions, timeZone = timeZone()).copy(
                        computer = mac?.name,
                        otherAccounts = mac?.toOtherAccounts(
                            own = live.alias,
                            limits = report.limits,
                        ) ?: persistentListOf(),
                    ),
                    phase = live.state.toChatPhase(),
                    isInTmux = live.isInTmux,
                )
            }
        }
    }

    /** The draft left here before comes back, and every change to it is kept for the next time. */
    private fun Scope.keepDraft() {
        val key = "chat|$macId|$sessionId"
        val kept = draftRepository.draft(key)
        if (kept.isNotEmpty() && state.draft.isEmpty()) {
            setState { copy(draft = kept) }
        }
        observe(states.map { screen -> screen.draft }.distinctUntilChanged()) { draft ->
            draftRepository.setDraft(key = key, text = draft)
        }
    }

    override fun Scope.onIntent(intent: ChatIntent) {
        when (intent) {
            is ChatIntent.Draft -> {
                dictation.postIntent(DictationIntent.Stop)
                setState { copy(draft = intent.text) }
                if (intent.text.startsWith(SLASH)) {
                    slash.postIntent(SlashIntent.Ask)
                }
            }

            is ChatIntent.Slash -> slash.postIntent(SlashIntent.Choose(name = intent.name))

            ChatIntent.Send -> {
                dictation.postIntent(DictationIntent.Stop)
                send()
            }

            is ChatIntent.Resend -> resend(id = intent.id)

            is ChatIntent.Edit -> {
                dictation.postIntent(DictationIntent.Stop)
                edit(id = intent.id)
            }

            ChatIntent.Listen -> dictation.postIntent(DictationIntent.Listen(draft = state.draft))

            ChatIntent.StopListening -> dictation.postIntent(DictationIntent.Stop)

            ChatIntent.Record -> {
                dictation.postIntent(DictationIntent.Stop)
                recording.postIntent(RecordingIntent.Record(draft = state.draft))
            }

            ChatIntent.FinishRecording -> recording.postIntent(RecordingIntent.Finish)

            ChatIntent.DropRecording -> recording.postIntent(RecordingIntent.Drop)

            is ChatIntent.Read -> reading.postIntent(ReadingIntent.Read(messageId = intent.id))

            ChatIntent.StopReading -> reading.postIntent(ReadingIntent.Stop)

            ChatIntent.Stop -> run(name = CommandName.Interrupt, args = mapOf(SESSION_ID to sessionId))

            ChatIntent.Escape -> escape()

            is ChatIntent.Agent -> agent.postIntent(intent.intent)

            is ChatIntent.Attachments -> attachments.postIntent(intent.intent)

            ChatIntent.LoadEarlier -> loadEarlier()

            ChatIntent.Reload -> launch { loadNewest() }

            is ChatIntent.Option -> choose(optionId = intent.id)

            is ChatIntent.Pick -> pick(label = intent.label)

            ChatIntent.Next -> next()
        }
    }

    private fun session(): Flow<LiveSession?> {
        return sessionRepository.sessions()
            .map { sessions -> sessions.firstOrNull { session -> session.isThis() } }
            .distinctUntilChanged()
    }

    private fun LiveSession.isThis(): Boolean {
        return macId == this@ChatLogic.macId && id == sessionId
    }

    private fun ask(): Flow<ChatAsk?> {
        return askSharedRepository.asks()
            .map { asks -> asks.firstOrNull { ask -> ask.macId == macId && ask.sessionId == sessionId }?.toChatAsk() }
            .distinctUntilChanged()
    }

    /**
     * What this phone kept of the conversation, at once, unless the computer's newest page came first: the chat opens
     * with it, the computer off too, and what is new is laid over it once read.
     */
    private suspend fun Scope.showKept() {
        val kept = safeCall { sessionRepository.keptHistory(macId = macId, sessionId = sessionId) }.getOrNull()
            ?: return
        val messages = kept.messages.toChatMessageItems(timeZone = timeZone())
        setState {
            if (isLoaded) {
                this
            } else {
                copy(messages = messages.toImmutableList(), before = kept.before, isLoaded = true)
            }
        }
    }

    private suspend fun Scope.loadNewest() {
        safeCall { sessionRepository.history(macId = macId, sessionId = sessionId, before = null) }
            .onSuccess { page ->
                val newest = page.messages.toChatMessageItems(timeZone = timeZone())
                setState {
                    val isKept = newest.isNotEmpty() && messages.any { message -> message.id == newest.first().id }
                    copy(
                        messages = messages.withNewest(newest),
                        before = if (isKept) {
                            before
                        } else {
                            page.before
                        },
                        outgoing = outgoing.notShownIn(page.messages).toImmutableList(),
                        isLoaded = true,
                        hasFailed = false,
                    )
                }
            }
            .onFailure { setState { copy(hasFailed = !isLoaded) } }
    }

    private fun Scope.loadEarlier() {
        val before = state.before
        if (before == null || state.isLoadingEarlier) {
            return
        }
        setState { copy(isLoadingEarlier = true) }
        launch {
            safeCall { sessionRepository.history(macId = macId, sessionId = sessionId, before = before) }
                .onSuccess { page ->
                    val earlier = page.messages.toChatMessageItems(timeZone = timeZone())
                    setState {
                        copy(
                            messages = (earlier + messages).toImmutableList(),
                            before = page.before,
                            isLoadingEarlier = false,
                        )
                    }
                }
                .onFailure {
                    setState { copy(isLoadingEarlier = false) }
                    emit(ChatEffect.Message(Res.string.sessions_unanswered.ui()))
                }
        }
    }

    /** The cleared agent's conversation is a new one: what is shown goes, and the newest page is read. */
    private fun Scope.startOver() {
        setState { copy(messages = persistentListOf(), before = null, outgoing = persistentListOf()) }
        launch { loadNewest() }
    }

    /**
     * An answer in the user's own words goes with the question's; words for a point with no open ask go by command,
     * typed into a stuck screen as they are; any other text is a message, shown at once.
     */
    private fun Scope.send() {
        val text = state.draft.trim()
        if (state.attachments.items.isNotEmpty() && state.takesFiles()) {
            sendWithFiles(text = text)
            return
        }
        if (text.isEmpty()) {
            return
        }
        val command = state.pointCommand()
        if (command != null) {
            typed(name = command, text = text)
            return
        }
        if (state.ask?.kind == ChatAskKind.Question) {
            answerQuestion(
                answer = text,
                onDone = {
                    setState {
                        copy(
                            draft = if (draft.trim() == text) {
                                ""
                            } else {
                                draft
                            },
                        )
                    }
                },
            )
            return
        }
        val sentAt = clock.now().toEpochMilliseconds()
        val outgoing = text.toOutgoing(sentAt = sentAt, timeZone = timeZone())
        if (state.outgoing.any { sent -> sent.id == outgoing.id }) {
            return
        }
        setState { copy(draft = "", outgoing = (this.outgoing + outgoing).toImmutableList()) }
        deliver(outgoing = outgoing)
    }

    /**
     * Photos and files go with a message typed into the pane, once each is on the server: the words, if any, and the
     * uploads' ids; a message is not sent while one still goes up or did not.
     */
    private fun Scope.sendWithFiles(text: String) {
        val files = state.attachments
        if (files.isPending) {
            emit(ChatEffect.Message(Res.string.chat_attach_waiting.ui()))
            return
        }
        val sentAt = clock.now().toEpochMilliseconds()
        val outgoing = text.toOutgoing(sentAt = sentAt, timeZone = timeZone()).copy(
            files = files.items.map { item -> item.name }.toImmutableList(),
            uploadIds = files.uploadIds.toImmutableList(),
        )
        if (state.outgoing.any { sent -> sent.id == outgoing.id }) {
            return
        }
        attachments.postIntent(ChatAttachmentsIntent.Sent)
        setState { copy(draft = "", outgoing = (this.outgoing + outgoing).toImmutableList()) }
        deliver(outgoing = outgoing)
    }

    /** Whether the composer's words are a message now — what photos and files can go with. */
    private fun ChatState.takesFiles(): Boolean {
        return pointCommand() == null && ask?.kind != ChatAskKind.Reply && ask?.kind != ChatAskKind.Question
    }

    /** The command the composer's words go by now; `null` when they answer the open ask or are a message. */
    private fun ChatState.pointCommand(): CommandName? {
        val agent = agent ?: return null
        return when {
            agent.state == SessionState.Stuck -> CommandName.AgentType
            agent.point == null || ask?.kind == ChatAskKind.Reply || ask?.kind == ChatAskKind.Question -> null
            agent.state == SessionState.Asks || agent.state == SessionState.Permission -> CommandName.AgentAnswer
            else -> null
        }
    }

    /**
     * The words show in the thread until the computer typed them, and go back into the draft if it did not. Those for a
     * stuck screen go one after another; an answer to a point goes alone, for the next one could answer another point.
     */
    private fun Scope.typed(
        name: CommandName,
        text: String,
    ) {
        val isAlone = name != CommandName.AgentType
        if (isAlone && state.isSending) {
            return
        }
        val sentAt = clock.now().toEpochMilliseconds()
        typings += 1
        val outgoing = text.toOutgoing(sentAt = sentAt, timeZone = timeZone(), number = typings)
        setState {
            copy(
                draft = "",
                isSending = isSending || isAlone,
                outgoing = (this.outgoing + outgoing).toImmutableList(),
            )
        }
        launch {
            val isTaken = typing.withLock { ran(name = name, args = mapOf(SESSION_ID to sessionId, TEXT to text)) }
            setState {
                copy(
                    isSending = isSending && !isAlone,
                    outgoing = this.outgoing.filterNot { sent -> sent.id == outgoing.id }.toImmutableList(),
                    draft = if (isTaken) {
                        draft
                    } else {
                        listOf(text, draft.trim()).filter { part -> part.isNotEmpty() }.joinToString(" ")
                    },
                )
            }
        }
    }

    private fun Scope.escape() {
        val keys = state.toChatPoint()?.escapeKeys ?: return
        run(name = CommandName.AgentKeys, args = mapOf(SESSION_ID to sessionId, KEYS to keys))
    }

    private fun Scope.resend(id: String) {
        val outgoing = state.outgoing.firstOrNull { sent -> sent.id == id && sent.delivery == ChatDelivery.Failed }
            ?: return
        setDelivery(id = id, delivery = ChatDelivery.Sending)
        deliver(outgoing = outgoing)
    }

    /** The message comes off the thread and goes before what is in the draft. */
    private fun Scope.edit(id: String) {
        val outgoing = state.outgoing.firstOrNull { sent -> sent.id == id && sent.delivery == ChatDelivery.Failed }
            ?: return
        val carried = outgoing.files.zip(outgoing.uploadIds) { name, uploadId ->
            ChatAttachment(
                id = uploadId,
                name = name,
                isPhoto = false,
                size = null,
                percent = null,
                uploadId = uploadId,
            )
        }
        if (carried.isNotEmpty()) {
            attachments.postIntent(ChatAttachmentsIntent.Restore(items = carried))
        }
        setState {
            copy(
                draft = listOf(outgoing.text, draft.trim()).filter { text -> text.isNotEmpty() }.joinToString(" "),
                outgoing = this.outgoing.filterNot { sent -> sent.id == id }.toImmutableList(),
            )
        }
    }

    /** Where the session takes a message now: the reply its stop waits for, else typed into its pane. */
    private fun Scope.deliver(outgoing: ChatOutgoing) {
        val reply = state.ask?.takeIf { ask -> ask.kind == ChatAskKind.Reply && outgoing.uploadIds.isEmpty() }
        launch {
            val isDelivered = if (reply != null) {
                replied(askId = reply.id, text = outgoing.text)
            } else {
                ran(name = CommandName.Send, args = outgoing.toSendArgs())
            }
            setDelivery(
                id = outgoing.id,
                delivery = if (isDelivered) {
                    ChatDelivery.Sent
                } else {
                    ChatDelivery.Failed
                },
            )
        }
    }

    /** `send`'s arguments: the session, the words, and the photos' and files' upload ids, comma-separated. */
    private fun ChatOutgoing.toSendArgs(): Map<String, String> {
        val args = mapOf(SESSION_ID to sessionId, TEXT to text)
        return if (uploadIds.isEmpty()) {
            args
        } else {
            args + (UPLOAD_IDS to uploadIds.joinToString(separator = ","))
        }
    }

    /** Whether the Mac took the reply: written while the ask is open is not enough, its Mac may be away. */
    private suspend fun Scope.replied(
        askId: String,
        text: String,
    ): Boolean {
        val isAnswered = safeCall { askSharedRepository.reply(askId = askId, text = text) }.getOrElse {
            emit(ChatEffect.Message(Res.string.sessions_not_sent.ui()))
            return false
        }
        if (!isAnswered) {
            emit(ChatEffect.Message(Res.string.chat_ask_gone.ui()))
            return false
        }
        val isTaken = safeCall { askSharedRepository.isTaken(askId = askId) }.getOrDefault(false)
        if (!isTaken) {
            emit(ChatEffect.Message(Res.string.chat_not_taken.ui()))
        }
        return isTaken
    }

    private fun Scope.setDelivery(
        id: String,
        delivery: ChatDelivery,
    ) {
        setState {
            copy(
                outgoing = outgoing.map { sent ->
                    if (sent.id == id) {
                        sent.copy(delivery = delivery)
                    } else {
                        sent
                    }
                }.toImmutableList(),
            )
        }
    }

    private fun Scope.choose(optionId: String) {
        val ask = state.ask
        if (ask == null || !state.isAnsweredByAsk()) {
            run(name = CommandName.AgentAnswer, args = mapOf(SESSION_ID to sessionId, CHOICE to optionId))
            return
        }
        if (ask.kind == ChatAskKind.Question) {
            answerQuestion(answer = optionId)
        } else {
            answerAsk { askSharedRepository.choose(askId = ask.id, optionId = optionId) }
        }
    }

    private fun Scope.pick(label: String) {
        setState {
            val picked = if (label in picked) {
                picked - label
            } else {
                picked + label
            }
            copy(picked = picked.toImmutableSet())
        }
    }

    /** The labels picked for the question asked now, in its options' order. */
    private fun Scope.next() {
        val question = state.ask?.questions?.getOrNull(state.answers.size) ?: return
        val picked = question.options.map { option -> option.label }.filter { label -> label in state.picked }
        if (picked.isNotEmpty()) {
            answerQuestion(answer = picked.joinToString(separator = LABEL_SEPARATOR))
        }
    }

    /** Keeps [answer] for the question asked now; the last one sends them all, and comes off again if not sent. */
    private fun Scope.answerQuestion(
        answer: String,
        onDone: Scope.() -> Unit = {},
    ) {
        val ask = state.ask ?: return
        if (state.isAnswering) {
            return
        }
        val answers = (state.answers + answer).toImmutableList()
        setState { copy(answers = answers, picked = persistentSetOf()) }
        if (answers.size < ask.questions.size) {
            onDone()
            return
        }
        answerAsk(
            onDone = onDone,
            onNotSent = { setState { copy(answers = answers.dropLast(1).toImmutableList()) } },
        ) {
            askSharedRepository.answerQuestions(askId = ask.id, answers = answers)
        }
    }

    private fun Scope.answerAsk(
        onDone: Scope.() -> Unit = {},
        onNotSent: Scope.() -> Unit = {},
        answer: suspend () -> Boolean,
    ) {
        if (state.isAnswering) {
            return
        }
        setState { copy(isAnswering = true) }
        launch {
            safeCall { answer() }
                .onSuccess { isAnswered ->
                    setState { copy(isAnswering = false) }
                    if (isAnswered) {
                        onDone()
                    } else {
                        emit(ChatEffect.Message(Res.string.chat_ask_gone.ui()))
                    }
                }
                .onFailure {
                    setState { copy(isAnswering = false) }
                    onNotSent()
                    emit(ChatEffect.Message(Res.string.sessions_not_sent.ui()))
                }
        }
    }

    private fun Scope.run(
        name: CommandName,
        args: Map<String, String>,
    ) {
        if (state.isSending) {
            return
        }
        setState { copy(isSending = true) }
        launch {
            ran(name = name, args = args)
            setState { copy(isSending = false) }
        }
    }

    /** Whether the command ran on the Mac; else the screen says why not. */
    private suspend fun Scope.ran(
        name: CommandName,
        args: Map<String, String>,
    ): Boolean {
        val outcome = safeCall { commandSharedRepository.run(macId = macId, name = name, args = args) }.getOrElse {
            emit(ChatEffect.Message(Res.string.sessions_not_sent.ui()))
            return false
        }
        val error = outcome.toChatError() ?: return true
        emit(ChatEffect.Message(error))
        return false
    }
}

/** A session changes on every tool call: the page is read once it has been quiet this long. */
private val RefreshDelay = 1.seconds

private const val SESSION_ID = "sessionId"
private const val SLASH = "/"
private const val TEXT = "text"
private const val UPLOAD_IDS = "uploadIds"
private const val CHOICE = "choice"
private const val KEYS = "keys"

/** How Claude Code's own form joins the answers of a question that takes several. */
private const val LABEL_SEPARATOR = ", "
