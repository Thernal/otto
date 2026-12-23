package io.thernal.otto.features.otto.impl.presentation.view.otto

import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.navigation.api.domain.DeepLinkSource
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkIngress
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.logic.slice.Slice
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.observe
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.features.otto.impl.domain.model.OttoFileVerdict
import io.thernal.otto.features.otto.impl.domain.model.OttoMessage
import io.thernal.otto.features.otto.impl.domain.model.OttoPickedFile
import io.thernal.otto.features.otto.impl.domain.model.OttoUpload
import io.thernal.otto.features.otto.impl.domain.model.ottoFileVerdict
import io.thernal.otto.features.otto.impl.domain.repository.OttoFileRepository
import io.thernal.otto.features.otto.impl.domain.repository.OttoRepository
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.OttoActionLogic
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.isOttoActionRunAvailable
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OTTO_PAGE
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OTTO_PHOTOS
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoAttachment
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoEffect
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoState
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoUploadStatus
import io.thernal.otto.features.otto.impl.presentation.view.otto.dictation.OttoDictationLogic
import io.thernal.otto.features.otto.impl.presentation.view.otto.dictation.contract.OttoDictationEffect
import io.thernal.otto.features.otto.impl.presentation.view.otto.dictation.contract.OttoDictationIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.OttoFilesLogic
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract.OttoFilesEffect
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.isInMainChat
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.isNoise
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.named
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoMacItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoManagerItems
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoMessageItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoPlace
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoQuoteItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoReply
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoSearchItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoStatus
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.withReplies
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPlace
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoSayKeyItem
import io.thernal.otto.features.sessions.api.domain.repository.SessionSharedRepository
import io.thernal.otto.features.sessions.api.domain.repository.SpeechSharedRepository
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_file_corrupt
import otto.features.otto.impl.generated.resources.otto_file_not_opened
import otto.features.otto.impl.generated.resources.otto_file_too_large
import otto.features.otto.impl.generated.resources.otto_file_unreadable
import otto.features.otto.impl.generated.resources.otto_file_uploading_wait
import otto.features.otto.impl.generated.resources.otto_key_not_run
import otto.features.otto.impl.generated.resources.otto_not_heard
import otto.features.otto.impl.generated.resources.otto_not_run
import otto.features.otto.impl.generated.resources.otto_not_sent
import otto.features.otto.impl.generated.resources.otto_nothing_heard
import otto.features.otto.impl.generated.resources.otto_renew_sent
import otto.features.otto.impl.generated.resources.otto_reply_missing
import otto.features.otto.impl.generated.resources.otto_stop_sent

/**
 * The manager chat with Otto: its messages from the phone's copy, the newest [OTTO_PAGE] first and more as the chat
 * nears its top; Otto's state. A message sent shows at once and says where it is until Otto's Mac takes it. The search
 * goes over the whole history.
 */
internal class OttoLogic(
    private val ottoRepository: OttoRepository,
    ottoFileRepository: OttoFileRepository,
    private val sessionSharedRepository: SessionSharedRepository,
    speechSharedRepository: SpeechSharedRepository,
    private val deepLinkIngress: DeepLinkIngress,
    private val timeZone: () -> TimeZone = TimeZone::currentSystemDefault,
    private val clock: Clock = Clock.System,
    private val ticks: Flow<Instant> = ticks(clock = clock),
    isActionRunAvailable: Boolean = isOttoActionRunAvailable,
) : Logic<OttoState, OttoIntent, OttoEffect> {
    private typealias Scope = StoreScope<OttoState, OttoEffect>

    private val actions = Slice<OttoState, OttoEffect, _, _, Nothing>(
        logic = OttoActionLogic(ottoRepository = ottoRepository, isRunAvailable = isActionRunAvailable, clock = clock),
        get = OttoState::actions,
        set = { actions -> copy(actions = actions) },
        // The cards emit nothing: Run is sent with no prompt.
        onEffect = { _: Nothing -> },
    )

    private val dictation = Slice<OttoState, OttoEffect, _, _, OttoDictationEffect>(
        logic = OttoDictationLogic(speechSharedRepository = speechSharedRepository),
        get = OttoState::dictation,
        set = { dictation -> copy(dictation = dictation) },
        onEffect = { effect ->
            when (effect) {
                is OttoDictationEffect.Heard -> setState { copy(draft = effect.draft) }
                OttoDictationEffect.NothingHeard -> emit(OttoEffect.Message(Res.string.otto_nothing_heard.ui()))
                is OttoDictationEffect.Failed -> emit(OttoEffect.Message(Res.string.otto_not_heard.ui(effect.reason)))
            }
        },
    )

    private val files = Slice<OttoState, OttoEffect, _, _, OttoFilesEffect>(
        logic = OttoFilesLogic(ottoFileRepository = ottoFileRepository),
        get = OttoState::files,
        set = { files -> copy(files = files) },
        onEffect = { effect ->
            when (effect) {
                is OttoFilesEffect.Opened -> emit(OttoEffect.OpenFile(file = effect.file, path = effect.path))

                is OttoFilesEffect.NotOpened -> emit(
                    OttoEffect.Message(
                        if (effect.isCorrupt) {
                            Res.string.otto_file_corrupt.ui()
                        } else {
                            Res.string.otto_file_not_opened.ui()
                        },
                    ),
                )
            }
        },
    )

    private val requested = MutableStateFlow(OTTO_PAGE)
    private val query = MutableStateFlow("")

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    override fun Scope.onStart() {
        actions.attach(this)
        files.attach(this)
        dictation.attach(this)
        observe(ottoRepository.assistant()) { assistant ->
            setState { copy(status = assistant.toOttoStatus(), place = assistant.toOttoPlace()) }
        }
        launch {
            // Offline, the messages the phone keeps are what there is to show.
            delay(PlaceKnownWithin)
            setState { copy(place = place.takeIf { known -> known != OttoPlace.Unknown } ?: OttoPlace.Chat) }
        }
        observe(
            combine(ottoRepository.assistant(), sessionSharedRepository.macs(), ticks, ::Triple),
        ) { (assistant, macs, now) ->
            val otto = macs.firstOrNull { mac -> mac.id == assistant?.macId }
            setState { copy(mac = otto?.toOttoMacItem(now = now, timeZone = timeZone())) }
        }
        observe(
            combine(ottoRepository.managers(), sessionSharedRepository.macs(), ticks, ::Triple),
        ) { (managers, macs, now) ->
            setState { copy(managers = managers.toOttoManagerItems(macs = macs, now = now, timeZone = timeZone())) }
        }
        observe(
            requested.flatMapLatest { limit -> ottoRepository.messages(limit = limit, taskId = null) },
        ) { messages ->
            show(messages = messages)
        }
        search()
    }

    /** The other manager's chat shows from its newest page; the reply in progress was to this one's message. */
    private fun Scope.chooseManager(macId: String) {
        setState { copy(isChoosingManager = false) }
        if (state.managers.any { manager -> manager.macId == macId && manager.isCurrent }) {
            return
        }
        requested.value = OTTO_PAGE
        setState { copy(limit = OTTO_PAGE, hasEarlier = false, reply = null, focusId = null, highlightId = null) }
        launch { val _ = safeCall { ottoRepository.chooseManager(macId = macId) } }
    }

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    private fun Scope.search() {
        val found = query
            .debounce(SearchDelay)
            .flatMapLatest { words ->
                if (words.isBlank()) {
                    flowOf(null)
                } else {
                    ottoRepository.search(query = words.trim(), limit = SEARCH_LIMIT)
                }
            }
        observe(found) { messages ->
            val zone = timeZone()
            val today = clock.now().toLocalDateTime(zone).date.toEpochDays()
            val words = query.value.trim()
            setState {
                copy(
                    results = messages.orEmpty()
                        .filter { message -> message.taskId == null }
                        .map { message -> message.toOttoSearchItem(query = words, timeZone = zone, today = today) }
                        .toImmutableList(),
                    isSearched = messages != null,
                )
            }
        }
    }

    override fun Scope.onIntent(intent: OttoIntent) {
        when (intent) {
            is OttoIntent.Draft -> {
                dictation.postIntent(OttoDictationIntent.Stop)
                setState { copy(draft = intent.text) }
            }

            OttoIntent.Send -> {
                dictation.postIntent(OttoDictationIntent.Stop)
                send()
            }

            OttoIntent.Listen -> dictation.postIntent(OttoDictationIntent.Listen(draft = state.draft))

            OttoIntent.StopListening -> dictation.postIntent(OttoDictationIntent.Stop)

            is OttoIntent.Resend -> launch {
                if (!ottoRepository.resend(id = intent.id)) {
                    emit(OttoEffect.Message(Res.string.otto_not_sent.ui()))
                }
            }

            OttoIntent.Interrupt -> command(done = Res.string.otto_stop_sent) { ottoRepository.interrupt() }

            OttoIntent.Renew -> command(done = Res.string.otto_renew_sent) { ottoRepository.renew() }

            OttoIntent.OpenSearch -> setState { copy(isSearching = true) }

            OttoIntent.CloseSearch -> closeSearch()

            is OttoIntent.Query -> {
                query.value = intent.text
                setState { copy(query = intent.text, isSearched = isSearched && intent.text.isNotBlank()) }
            }

            is OttoIntent.OpenResult -> open(id = intent.id)

            OttoIntent.Focused -> setState { copy(focusId = null) }

            // Until the longer page is read, the thread has no earlier messages to ask for.
            OttoIntent.NearTop -> if (state.hasEarlier) {
                requested.value = state.limit + OTTO_PAGE
                setState { copy(limit = requested.value, hasEarlier = false) }
            }

            is OttoIntent.Action -> actions.postIntent(intent.intent)

            is OttoIntent.File -> files.postIntent(intent.intent)

            is OttoIntent.Reply -> reply(intent = intent)

            is OttoIntent.SayKey -> tapSayKey(messageId = intent.messageId, key = intent.key)

            is OttoIntent.SayKeyConfirmed -> sendSayKey(messageId = intent.messageId, key = intent.key)

            is OttoIntent.SayLink -> deepLinkIngress.publish(
                uri = intent.route,
                source = DeepLinkSource.IN_APP_NOTIFICATION,
            )

            is OttoIntent.StartReply -> startReply(intent = intent)

            OttoIntent.CancelReply -> setState { copy(reply = null) }

            OttoIntent.OpenManagers -> setState { copy(isChoosingManager = true) }

            OttoIntent.CloseManagers -> setState { copy(isChoosingManager = false) }

            is OttoIntent.ChooseManager -> chooseManager(macId = intent.macId)

            is OttoIntent.AddPhoto -> setState {
                if (photos.size < OTTO_PHOTOS) copy(photos = photos.toPersistentList().add(intent.photo)) else this // TODO: Detekt [BracesOnIfStatements: Missing braces on this branch, add them., Deprecation: add is deprecated with message "Use adding() instead. For more details, read the documentation for this function."]
            }

            is OttoIntent.RemovePhoto -> setState {
                copy(photos = photos.filterIndexed { index, _ -> index != intent.index }.toImmutableList())
            }

            is OttoIntent.AddFile -> addFile(picked = intent.file)

            is OttoIntent.RetryFile -> state.attachments.firstOrNull { it.file.id == intent.id }?.let { attachment ->
                setFile(id = intent.id, status = OttoUploadStatus.Uploading(progress = 0f))
                upload(file = attachment.file)
            }

            is OttoIntent.RemoveFile -> removeFile(id = intent.id)

            is OttoIntent.OpenQuote -> openQuote(id = intent.messageId)
        }
    }

    private fun Scope.startReply(intent: OttoIntent.StartReply) {
        val message = state.messages.firstOrNull { shown -> shown.id == intent.messageId } ?: return
        val reply = message.toOttoReply(selected = intent.selected?.takeIf { words -> words.isNotBlank() })
        setState { copy(reply = reply) }
    }

    /** The message a quote stands for is scrolled to and lit; one this chat does not show says so. */
    private fun Scope.openQuote(id: String) {
        launch {
            val isLoaded = state.messages.any { shown -> shown.id == id }
            if (!isLoaded && !isInChat(id = id)) {
                emit(OttoEffect.Message(text = Res.string.otto_reply_missing.ui(), isError = false))
                return@launch
            }
            if (!isLoaded) {
                focus(id = id)
            } else {
                setState { copy(focusId = id) }
            }
            setState { copy(highlightId = id) }
            delay(HIGHLIGHT)
            setState {
                if (highlightId == id) {
                    copy(highlightId = null)
                } else {
                    this
                }
            }
        }
    }

    /** Whether the message, known to the phone though maybe not read yet, is one this chat shows. */
    private suspend fun isInChat(id: String): Boolean {
        val message = safeCall { ottoRepository.message(id = id) }.getOrNull() ?: return false
        if (message.taskId != null) {
            return false
        }
        val item = message.toOttoMessageItem(timeZone = timeZone(), today = 0L)
        return item.isInMainChat(taskId = message.aboutTask)
    }

    private fun Scope.reply(intent: OttoIntent.Reply) {
        if (intent.key in state.replied) {
            return
        }
        setState { copy(replied = (replied + intent.key).toImmutableSet()) }
        launch {
            val isSent = safeCall { ottoRepository.send(text = intent.text, taskId = null) }
                .getOrDefault(false)
            if (!isSent) {
                // Marked "Not sent" in place in the chat, so no line under the screen as well.
                setState { copy(replied = (replied - intent.key).toImmutableSet()) }
            }
        }
    }

    /** Starting an agent is confirmed by the owner first, as everywhere on the phone. */
    private fun Scope.tapSayKey(
        messageId: String,
        key: OttoSayKeyItem,
    ) {
        if (messageId in state.sentSayKeys) {
            return
        }
        if (key.command.name == AGENT_START) {
            launch { emit(OttoEffect.CheckSayKey(messageId = messageId, key = key)) }
            return
        }
        sendSayKey(messageId = messageId, key = key)
    }

    /** One key of a message goes once; one not run frees the message's keys again. */
    private fun Scope.sendSayKey(
        messageId: String,
        key: OttoSayKeyItem,
    ) {
        if (messageId in state.sentSayKeys) {
            return
        }
        setState { copy(sentSayKeys = (sentSayKeys + messageId).toImmutableSet()) }
        launch {
            safeCall { ottoRepository.runSayCommand(command = key.command) }
                .onFailure {
                    setState { copy(sentSayKeys = (sentSayKeys - messageId).toImmutableSet()) }
                    emit(OttoEffect.Message(Res.string.otto_key_not_run.ui()))
                }
        }
    }

    private fun Scope.show(messages: List<OttoMessage>) {
        val zone = timeZone()
        val today = clock.now().toLocalDateTime(zone).date.toEpochDays()
        setState {
            copy(
                messages = messages
                    .filterNot { message -> message.isNoise() }
                    .mapNotNull { message ->
                        message.toOttoMessageItem(timeZone = zone, today = today)
                            .copy(reply = message.replyTo?.toOttoQuoteItem())
                            .takeIf { item -> item.isInMainChat(taskId = message.aboutTask) }
                    }
                    .named()
                    .withReplies()
                    .toImmutableList(),
                hasEarlier = messages.size >= limit,
                isLoaded = true,
            )
        }
    }

    private fun Scope.closeSearch() {
        query.value = ""
        setState { copy(isSearching = false, query = "", results = persistentListOf(), isSearched = false) }
    }

    /** A message found is scrolled to in the chat. */
    private fun Scope.open(id: String) {
        val found = state.results.firstOrNull { result -> result.id == id } ?: return
        closeSearch()
        launch { focus(id = found.id) }
    }

    /** Reads at least as far back as the message, then lets the thread scroll to it. */
    private suspend fun Scope.focus(id: String) {
        val message = safeCall { ottoRepository.message(id = id) }.getOrNull() ?: return
        val newer = safeCall { ottoRepository.countSince(createdAt = message.createdAt, taskId = null) }.getOrNull()
            ?: return
        if (newer > requested.value) {
            requested.value = newer + OTTO_PAGE
        }
        setState { copy(limit = requested.value, focusId = id) }
    }

    private fun Scope.send() {
        val text = state.draft.trim()
        val photos = state.photos
        val attachments = state.attachments
        if (text.isEmpty() && photos.isEmpty() && attachments.isEmpty()) {
            return
        }
        // A file not yet in Storage cannot be named: the message waits for it, or for the owner to retry or remove it.
        if (attachments.any { attachment -> attachment.status != OttoUploadStatus.Uploaded }) {
            launch { emit(OttoEffect.Message(Res.string.otto_file_uploading_wait.ui())) }
            return
        }
        val reply = state.reply
        val files = attachments.map { attachment -> attachment.file }
        files.forEach { file -> uploads.remove(file.id) }
        setState { copy(draft = "", reply = null, photos = persistentListOf(), attachments = persistentListOf()) }
        launch {
            // One not taken stays in the thread marked "Not sent", with Retry: no line under the screen as well.
            val _ = safeCall {
                ottoRepository.send(
                    text = text,
                    taskId = null,
                    replyTo = reply,
                    photos = photos,
                    files = files,
                )
            }
        }
    }

    /** The uploads in flight, by file id. */ // TODO: Detekt [ClassOrdering: property `uploads` should be declared before method declarations.]
    private val uploads = mutableMapOf<String, Job>()

    /** A picked file: over the limit or unreadable it is said so and goes no further; else it uploads at once. */
    private fun Scope.addFile(picked: OttoPickedFile) {
        val message = when (ottoFileVerdict(size = picked.size)) {
            OttoFileVerdict.Unreadable -> Res.string.otto_file_unreadable.ui(picked.name)
            OttoFileVerdict.TooLarge -> Res.string.otto_file_too_large.ui(picked.name)
            OttoFileVerdict.Accepted -> null
        }
        if (message != null) {
            launch { emit(OttoEffect.Message(message)) }
            return
        }
        val size = picked.size ?: return
        if (state.photos.size + state.attachments.size >= OTTO_PHOTOS) {
            return
        }
        val file = OttoUpload(
            id = ottoRepository.newFileId(),
            uri = picked.uri,
            name = picked.name,
            mime = picked.mime,
            size = size,
        )
        val attachment = OttoAttachment(file = file, status = OttoUploadStatus.Uploading(progress = 0f))
        setState { copy(attachments = (attachments + attachment).toImmutableList()) }
        upload(file = file)
    }

    private fun Scope.upload(file: OttoUpload) {
        uploads.remove(file.id)?.cancel()
        uploads[file.id] = launch {
            try {
                ottoRepository.uploadFile(file = file).collect { fraction ->
                    setFile(id = file.id, status = OttoUploadStatus.Uploading(progress = fraction))
                }
                setFile(id = file.id, status = OttoUploadStatus.Uploaded)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) { // TODO: Detekt [SwallowedException: The caught exception is swallowed. The original exception could be lost.]
                setFile(id = file.id, status = OttoUploadStatus.Failed)
            }
        }
    }

    private fun Scope.setFile(
        id: String,
        status: OttoUploadStatus,
    ) {
        setState {
            copy(
                attachments = attachments
                    .map { attachment ->
                        if (attachment.file.id == id) {
                            attachment.copy(
                                status = status,
                            )
                        } else {
                            attachment
                        }
                    }
                    .toImmutableList(),
            )
        }
    }

    private fun Scope.removeFile(id: String) {
        val file = state.attachments.firstOrNull { attachment -> attachment.file.id == id }?.file ?: return
        uploads.remove(id)?.cancel()
        setState { copy(attachments = attachments.filter { attachment -> attachment.file.id != id }.toImmutableList()) }
        launch { val _ = safeCall { ottoRepository.discardFile(file = file) } }
    }

    /** A command to Otto's Mac: a line says it went, or that it did not. */
    private fun Scope.command(
        done: StringResource,
        run: suspend () -> Unit,
    ) {
        launch {
            safeCall { run() }
                .onSuccess { emit(OttoEffect.Message(text = done.ui(), isError = false)) }
                .onFailure { emit(OttoEffect.Message(Res.string.otto_not_run.ui())) }
        }
    }
}

internal fun ticks(clock: Clock): Flow<Instant> {
    return flow {
        while (true) {
            emit(clock.now())
            delay(TICK)
        }
    }
}

private const val AGENT_START = "agentStart"
private const val SEARCH_LIMIT = 100
private val PlaceKnownWithin = 3.seconds
private val HIGHLIGHT = 1200.milliseconds
private val TICK = 30.seconds
private val SearchDelay = 300.milliseconds
