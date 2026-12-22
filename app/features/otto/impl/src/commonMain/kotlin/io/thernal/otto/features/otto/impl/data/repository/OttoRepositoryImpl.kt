package io.thernal.otto.features.otto.impl.data.repository

import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.firebase.database.api.data.DatabaseException
import io.thernal.otto.core.protocol.AssistantDto
import io.thernal.otto.features.otto.api.domain.model.OttoSharedLocal
import io.thernal.otto.features.otto.impl.data.mapper.toLocal
import io.thernal.otto.core.protocol.ChatHistoryDto
import io.thernal.otto.core.protocol.ChatRole
import io.thernal.otto.core.protocol.FILE_UPLOAD_CHUNK_BYTES
import io.thernal.otto.core.protocol.FileUploadDto
import io.thernal.otto.core.protocol.UploadDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.features.otto.impl.data.mapper.toSayCommandName
import io.thernal.otto.features.otto.impl.domain.model.OTTO_FILE_MAX_BYTES
import io.thernal.otto.features.otto.impl.data.source.OttoUriReader
import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.otto.impl.data.mapper.toDigest
import io.thernal.otto.features.otto.impl.data.mapper.toOttoAction
import io.thernal.otto.features.otto.impl.data.mapper.toOttoActionEntity
import io.thernal.otto.features.otto.impl.data.mapper.toOttoAssistant
import io.thernal.otto.features.otto.impl.data.mapper.toOttoManager
import io.thernal.otto.features.otto.impl.data.mapper.toOttoMessage
import io.thernal.otto.features.otto.impl.data.mapper.toOttoMessageEntity
import io.thernal.otto.features.otto.impl.data.mapper.toOttoTask
import io.thernal.otto.features.otto.impl.data.mapper.placeHues
import io.thernal.otto.features.otto.impl.data.mapper.toOttoProfile
import io.thernal.otto.features.otto.impl.data.mapper.toOttoTaskEntity
import io.thernal.otto.features.otto.impl.data.mapper.toStoredProfile
import io.thernal.otto.features.otto.impl.data.mapper.toTrust
import io.thernal.otto.features.otto.impl.data.mapper.toWire
import io.thernal.otto.features.otto.impl.data.model.NO_HUE
import io.thernal.otto.features.otto.impl.data.model.OttoMessageEntity
import io.thernal.otto.features.otto.impl.data.model.OttoTaskReadEntity
import io.thernal.otto.features.otto.impl.data.source.OttoDao
import io.thernal.otto.features.otto.impl.data.source.OttoLocalDataSource
import io.thernal.otto.features.otto.impl.data.source.OttoRemoteDataSource
import io.thernal.otto.features.otto.impl.data.source.OttoScreenLock
import io.thernal.otto.features.otto.impl.data.source.OttoSignatureVerifier
import io.thernal.otto.features.otto.impl.domain.model.OttoAction
import io.thernal.otto.features.otto.impl.domain.model.OttoActionBlock
import io.thernal.otto.features.otto.impl.domain.model.OttoActionOutcome
import io.thernal.otto.features.otto.impl.domain.model.OttoActionState
import io.thernal.otto.features.otto.impl.domain.model.OttoAssistant
import io.thernal.otto.features.otto.impl.domain.model.OttoDelivery
import io.thernal.otto.features.otto.impl.domain.model.OttoSayCommand
import io.thernal.otto.features.otto.impl.domain.model.OttoUpload
import io.thernal.otto.features.otto.impl.domain.model.OttoManager
import io.thernal.otto.features.otto.impl.domain.model.OttoMessage
import io.thernal.otto.features.otto.api.domain.model.ottoFileSizeText
import io.thernal.otto.features.otto.impl.domain.model.OttoProfile
import io.thernal.otto.features.otto.impl.domain.model.OttoPhoto
import io.thernal.otto.features.otto.impl.domain.model.OttoReply
import io.thernal.otto.features.otto.impl.domain.model.OttoTask
import io.thernal.otto.features.otto.impl.domain.model.blockAt
import io.thernal.otto.features.otto.impl.domain.model.countNeedingAttention
import io.thernal.otto.features.otto.impl.domain.model.invalidInputIds
import io.thernal.otto.features.otto.impl.domain.repository.OttoRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okio.buffer
import okio.HashingSource
import okio.Buffer
import kotlin.io.encoding.Base64
import kotlin.time.Duration.Companion.milliseconds
import io.thernal.otto.core.platform.api.domain.ServerClock
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

@Suppress("TooManyFunctions") // The chat's reads and search, its commands, the action cards and the sync's parts.
class OttoRepositoryImpl( // TODO: Detekt [LargeClass: Class OttoRepositoryImpl is too large. Consider splitting it into smaller pieces.]
    private val authSharedRepository: AuthSharedRepository,
    private val commandSharedRepository: CommandSharedRepository,
    private val ottoRemoteDataSource: OttoRemoteDataSource,
    private val ottoLocalDataSource: OttoLocalDataSource,
    private val ottoDao: OttoDao,
    private val screenLock: OttoScreenLock,
    private val signatureVerifier: OttoSignatureVerifier,
    private val uriReader: OttoUriReader,
    private val clock: Clock = Clock.System,
    private val serverClock: ServerClock = ServerClock { clock.now().toEpochMilliseconds() },
    private val verifyDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : OttoRepository {
    override fun assistant(): Flow<OttoAssistant?> {
        return shownAssistant()
            .map { assistant -> assistant?.toOttoAssistant() }
            .retried()
    }

    override fun assistantMacIds(): Flow<Set<String>> {
        return managing()
            .map { assistants -> assistants.map { assistant -> assistant.macId }.toSet() }
            .retried()
    }

    override fun localOttos(): Flow<Map<String, OttoSharedLocal>> {
        return ottoRemoteDataSource.assistants().map(List<AssistantDto>::localStates).retried()
    }

    private fun managing(): Flow<List<AssistantDto>> {
        return ottoRemoteDataSource.assistants().map(List<AssistantDto>::managing)
    }

    /** The one Otto the chat is with: the one it was with, while that computer has one, else the latest heard. */
    private fun shownAssistant(): Flow<AssistantDto?> {
        return combine(managing(), ottoLocalDataSource.keptOttoMacId()) { assistants, kept ->
            assistants.shown(kept = kept)
        }
            .distinctUntilChanged()
    }

    private fun List<AssistantDto>.shown(kept: String?): AssistantDto? {
        return firstOrNull { assistant -> assistant.macId == kept } ?: maxByOrNull { assistant -> assistant.updatedAt }
    }

    override fun managers(): Flow<List<OttoManager>> {
        return combine(
            managing(),
            ottoLocalDataSource.keptOttoMacId(),
            waiting(),
        ) { assistants, kept, waiting ->
            val current = assistants.shown(kept = kept)?.macId
            assistants.map { assistant ->
                assistant.toOttoManager(waiting = waiting[assistant.macId] ?: 0, isCurrent = assistant.macId == current)
            }
        }
            .distinctUntilChanged()
            .retried()
    }

    override suspend fun chooseManager(macId: String) {
        ottoLocalDataSource.setOttoMacId(macId = macId)
    }

    override fun waiting(): Flow<Map<String, Int>> {
        return combine(
            ottoDao.observeNewestOfManagers(),
            shownAssistant(),
            assistantMacIds(),
        ) { newest, shown, macIds ->
            val chats = newest.map { entity -> entity.toOttoMessage() }.groupBy { message -> message.profile }.values
            macIds.associateWith { macId ->
                chats.count { messages ->
                    messages
                        .filter { message ->
                            message.macId == macId || (message.macId == null && macId == shown?.macId) // TODO: Detekt [UnnecessaryParentheses: Parentheses in (message.macId == null && macId == shown?.macId) are unnecessary and can be replaced with: message.macId == null && macId == shown?.macId]
                        }
                        .maxWithOrNull(compareBy({ message -> message.createdAt }, { message -> message.id }))
                        ?.isAsking == true
                }
            }
        }
            .distinctUntilChanged()
    }

    override fun tasks(): Flow<List<OttoTask>> {
        return ottoDao.observeTasks().map { tasks -> tasks.map { task -> task.toOttoTask() } }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun messages(
        limit: Int,
        taskId: String?,
    ): Flow<List<OttoMessage>> {
        val messages = if (taskId == null) {
            combine(profile(), ottoLocalDataSource.keptOttoMacId(), ::Pair).flatMapLatest { (profile, macId) ->
                ottoDao.observeLatest(limit = limit, profile = profile.toWire(), macId = macId)
            }
        } else {
            ottoDao.observeLatestOfTask(taskId = taskId, limit = limit)
        }
        return messages.map { entities -> entities.map { entity -> entity.toOttoMessage() } }
    }

    override suspend fun message(id: String): OttoMessage? {
        return ottoDao.message(id = id)?.toOttoMessage()
    }

    override fun search(
        query: String,
        limit: Int,
    ): Flow<List<OttoMessage>> {
        val pattern = query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return ottoDao.search(pattern = pattern, limit = limit)
            .map { entities -> entities.map { entity -> entity.toOttoMessage() } }
    }

    override suspend fun countSince(
        createdAt: Long,
        taskId: String?,
    ): Int {
        return if (taskId == null) {
            ottoDao.countSince(
                createdAt = createdAt,
                profile = profile().first().toWire(),
                macId = ottoLocalDataSource.keptOttoMacId().first(),
            )
        } else {
            ottoDao.countSinceOfTask(taskId = taskId, createdAt = createdAt)
        }
    }

    override fun newestMessages(): Flow<Map<String, OttoMessage>> {
        return ottoDao.observeNewestOfTasks().map { entities ->
            entities
                .sortedWith(compareBy({ entity -> entity.createdAt }, { entity -> entity.id }))
                .mapNotNull { entity -> entity.taskId?.let { taskId -> taskId to entity.toOttoMessage() } }
                .toMap()
        }
    }

    override fun unreadCounts(): Flow<Map<String, Int>> {
        return flow {
            val since = ottoLocalDataSource.unreadSince(now = clock.now().toEpochMilliseconds())
            emitAll(
                ottoDao.observeUnread(since = since).map { rows -> rows.associate { row -> row.taskId to row.unread } },
            )
        }
    }

    override suspend fun markRead(
        taskId: String,
        readAt: Long,
    ) {
        val current = ottoDao.readAt(taskId = taskId)
        if (current == null || readAt > current) {
            ottoDao.upsertRead(OttoTaskReadEntity(taskId = taskId, readAt = readAt))
        }
    }

    override fun hasTaskNews(): Flow<Boolean> {
        return combine(tasks(), unreadCounts()) { tasks, unread ->
            tasks.countNeedingAttention(unread = unread) > 0
        }.distinctUntilChanged()
    }

    override fun newestMainMessages(): Flow<Map<OttoProfile, OttoMessage>> {
        return ottoDao.observeNewestOfProfiles().map { entities ->
            entities
                .sortedWith(compareBy({ entity -> entity.createdAt }, { entity -> entity.id }))
                .associate { entity -> entity.profile.toOttoProfile() to entity.toOttoMessage() }
        }
    }

    override fun profile(): Flow<OttoProfile> {
        return ottoLocalDataSource.profile()
    }

    override suspend fun setProfile(profile: OttoProfile) {
        ottoLocalDataSource.setProfile(profile = profile)
    }

    /** The photos of messages not yet taken: kept here, not in the database; a restart loses them, and with them the retry. */ // TODO: Detekt [ClassOrdering: property `pendingPhotos` should be declared before method declarations.]
    private val pendingPhotos = mutableMapOf<String, List<OttoPhoto>>()

    /** The files of messages not yet taken: already in the database, so a retry names them again and no more. */ // TODO: Detekt [ClassOrdering: property `pendingFiles` should be declared before method declarations.]
    private val pendingFiles = mutableMapOf<String, List<OttoUpload>>()

    override suspend fun send(
        text: String,
        taskId: String?,
        replyTo: OttoReply?,
        photos: List<OttoPhoto>,
        files: List<OttoUpload>,
    ): Boolean {
        val sentAt = clock.now().toEpochMilliseconds()
        // The main chat's message is the active profile's; a thread's belongs to its task, in every profile.
        val profile = if (taskId == null) {
            ottoLocalDataSource.profile().first().toWire().toStoredProfile()
        } else {
            null
        }
        val message = OttoMessageEntity(
            id = PHONE_ID + sentAt,
            role = ChatRole.Owner,
            text = text + photos.joinToString(separator = "") { photo -> "\n\n$PHOTO_OPEN${photo.name}$PHOTO_CLOSE" } +
                files.joinToString(separator = "") { file ->
                    "\n\n$FILE_OPEN${file.name} (${ottoFileSizeText(bytes = file.size)})$PHOTO_CLOSE"
                },
            taskId = taskId,
            source = PHONE,
            createdAt = sentAt,
            delivery = OttoDelivery.Sending,
            actionId = null,
            replyToId = replyTo?.messageId,
            replyToText = replyTo?.text,
            replyToAuthor = replyTo?.author?.toWire(),
            replyToTaskId = replyTo?.taskId,
            profile = profile,
            // The main chat's message is with the manager the chat is with; a thread's is its task's.
            macId = if (taskId == null) {
                ottoLocalDataSource.keptOttoMacId().first()
            } else {
                null
            },
        )
        if (photos.isNotEmpty()) {
            pendingPhotos[message.id] = photos
        }
        if (files.isNotEmpty()) {
            pendingFiles[message.id] = files
        }
        ottoDao.insertMessages(listOf(message))
        return deliver(message = message)
    }

    override suspend fun resend(id: String): Boolean {
        val message = ottoDao.message(id = id)?.takeIf { message -> message.delivery == OttoDelivery.Failed }
            ?: return false
        ottoDao.setDelivery(id = id, delivery = OttoDelivery.Sending)
        return deliver(message = message)
    }

    override suspend fun runSayCommand(command: OttoSayCommand) {
        val name = command.name.toSayCommandName() ?: throw Failure(message = "Not a key's command")
        val outcome = commandSharedRepository.run(macId = command.macId, name = name, args = command.args)
        if (outcome !is CommandOutcome.Done) {
            throw Failure(message = "The computer did not run the command")
        }
    }

    override suspend fun interrupt() {
        command(name = CommandName.OttoInterrupt, args = emptyMap())
    }

    override suspend fun renew() {
        command(name = CommandName.OttoRenew, args = emptyMap())
    }

    /** Each card checked against the keys pinned for its Mac, as they are now: a new pairing shows at once. */
    override fun actions(): Flow<List<OttoAction>> {
        return combine(ottoDao.observeActions(), authSharedRepository.macPins()) { actions, pins ->
            actions.mapNotNull { action -> action.toOttoAction(pin = pins[action.macId], verifier = signatureVerifier) }
        }.flowOn(verifyDispatcher)
    }

    override fun isScreenLockSet(): Boolean {
        return screenLock.isSet()
    }

    override suspend fun runAction(
        action: OttoAction,
        inputs: Map<String, String>,
    ): OttoActionOutcome {
        // The digest of what the card is, here and now — never the one the Mac wrote — and its trust, never the one shown.
        val pin = authSharedRepository.macPins().first()[action.macId]
        val shown = action.copy(
            computedDigest = action.toDigest(),
            trust = action.toTrust(pin = pin, verifier = signatureVerifier),
        )
        val block = OttoActionBlock.NoScreenLock.takeUnless { screenLock.isSet() }
            ?: shown.blockAt(now = clock.now().toEpochMilliseconds())
            ?: OttoActionBlock.InvalidInput.takeIf { shown.invalidInputIds(given = inputs).isNotEmpty() }
        if (block != null) {
            return OttoActionOutcome.Blocked(reason = block)
        }
        val args = buildJsonObject {
            put(key = ACTION_ID, value = shown.id)
            put(key = DIGEST, value = shown.computedDigest)
            if (inputs.isNotEmpty()) {
                put(key = INPUTS, element = JsonObject(inputs.mapValues { (_, value) -> JsonPrimitive(value) }))
            }
        }
        return commandSharedRepository.runJson(macId = shown.macId, name = CommandName.RunAction, args = args)
            .toActionOutcome()
    }

    override suspend fun declineAction(action: OttoAction): OttoActionOutcome {
        if (action.state != OttoActionState.Open) {
            return OttoActionOutcome.Blocked(reason = OttoActionBlock.Closed)
        }
        val args = mapOf(ACTION_ID to action.id)
        return commandSharedRepository.run(macId = action.macId, name = CommandName.DeclineAction, args = args)
            .toActionOutcome()
    }

    private fun CommandOutcome.toActionOutcome(): OttoActionOutcome {
        return when (this) {
            is CommandOutcome.Done -> OttoActionOutcome.Taken
            is CommandOutcome.Failed -> OttoActionOutcome.Refused(error = error)
            is CommandOutcome.Rejected -> OttoActionOutcome.Refused(error = error)
            CommandOutcome.Unanswered -> OttoActionOutcome.Unanswered
        }
    }

    override suspend fun sync() {
        authSharedRepository.pairedDeviceId().collectLatest { deviceId ->
            if (deviceId != null) {
                coroutineScope {
                    launch { moveMessages(deviceId = deviceId) }
                    launch { keepTasks() }
                    launch { keepActions() }
                    launch { keepOttoMac() }
                    launch { fetchHistory() }
                }
            }
        }
    }

    /** Once Otto's Mac took it, the message is kept under its id there, so the history finds it. */
    private suspend fun deliver(message: OttoMessageEntity): Boolean {
        val photos = pendingPhotos[message.id].orEmpty()
        val files = pendingFiles[message.id].orEmpty()
        // A photo or file line without its attachment — the app restarted since — cannot go again: "Not sent".
        if (photos.isEmpty() && files.isEmpty() && ATTACHMENT_LINE.containsMatchIn(message.text)) {
            ottoDao.setDelivery(id = message.id, delivery = OttoDelivery.Failed)
            return false
        }
        val args = buildMap {
            put(TEXT, message.text.replace(ATTACHMENT_LINE, "").trim())
            message.taskId?.let { taskId -> put(TASK_ID, taskId) }
            // `personal` is the chat as it was: nothing is said of it.
            message.profile?.takeIf { message.taskId == null }?.let { profile -> put(PROFILE, profile) }
            message.replyToId?.let { replyId ->
                put(REPLY_TO_ID, replyId)
                put(REPLY_TO_TEXT, message.replyToText.orEmpty())
                put(REPLY_TO_AUTHOR, message.replyToAuthor.orEmpty())
                message.replyToTaskId?.let { replyTask -> put(REPLY_TO_TASK_ID, replyTask) }
            }
        }
        val outcome = safeCall {
            command(
                name = CommandName.Tell,
                args = args,
                photos = photos,
                files = files,
            )
        }.getOrNull()
        val id = outcome?.output?.takeIf { output -> output.isNotBlank() }
        if (id == null) {
            ottoDao.setDelivery(id = message.id, delivery = OttoDelivery.Failed)
            return false
        }
        pendingPhotos.remove(message.id)
        pendingFiles.remove(message.id)
        ottoDao.deleteMessage(id = message.id)
        ottoDao.insertMessages(listOf(message.copy(id = id.trim(), delivery = OttoDelivery.Delivered)))
        return true
    }

    /** Throws unless Otto's Mac ran it. */
    private suspend fun command(
        name: CommandName,
        args: Map<String, String>,
        photos: List<OttoPhoto> = emptyList(),
        files: List<OttoUpload> = emptyList(),
    ): CommandOutcome.Done {
        val macId = macId(taskId = args[TASK_ID])
        val photoIds = if (macId == null) emptyList() else upload(macId = macId, photos = photos) // TODO: Detekt [BracesOnIfStatements: Missing braces on this branch, add them.]
        val ids = files.map { file -> file.id } + photoIds
        val named = if (ids.isEmpty()) args else args + (UPLOAD_IDS to ids.joinToString(separator = ",")) // TODO: Detekt [BracesOnIfStatements: Missing braces on this branch, add them.]
        val outcome = macId?.let { mac -> commandSharedRepository.run(macId = mac, name = name, args = named) }
        if (outcome !is CommandOutcome.Done && macId != null) {
            // Best effort: a photo no Mac read is taken back, so it does not wait in the database. A file stays: the
            // retry names it again, and the owner removing it from the draft takes it back.
            photoIds.forEach { id -> val _ = safeCall { ottoRemoteDataSource.withdrawUpload(macId = macId, id = id) } }
        }
        val failure = when (outcome) {
            is CommandOutcome.Done -> return outcome
            is CommandOutcome.Failed -> outcome.error
            is CommandOutcome.Rejected -> outcome.error
            CommandOutcome.Unanswered -> "Otto's computer did not answer"
            null -> "Otto runs on no computer"
        }
        throw Failure(message = failure)
    }

    override fun newFileId(): String {
        return ottoRemoteDataSource.newUploadId()
    }

    override fun uploadFile(file: OttoUpload): Flow<Float> {
        return flow {
            // Over the limit, it is refused before anything is read or written.
            checkSize(file = file)
            val macId = macId() ?: throw Failure(message = "Otto's computer is not known")
            emitAll(uploadFileTo(macId = macId, file = file))
        }
    }

    override fun uploadFileTo(
        macId: String,
        file: OttoUpload,
    ): Flow<Float> {
        return flow {
            checkSize(file = file)
            val deviceId = authSharedRepository.pairedDeviceId().first() ?: throw Failure(message = "Not paired")
            try {
                val sha256 = hashOf(file = file)
                val chunkCount = ((file.size + FILE_UPLOAD_CHUNK_BYTES - 1) / FILE_UPLOAD_CHUNK_BYTES).toInt()
                val meta = FileUploadDto(
                    deviceId = deviceId,
                    name = file.name.take(NAME_MAX),
                    mime = file.mime.take(MIME_MAX),
                    size = file.size,
                    chunkCount = chunkCount,
                    sha256 = sha256,
                    createdAt = serverClock.now(),
                )
                written { ottoRemoteDataSource.uploadFileMeta(macId = macId, id = file.id, meta = meta) }
                emit(0f)
                val source = uriReader.open(file.uri).buffer()
                try {
                    for (index in 0 until chunkCount) {
                        val bytes = withContext(ioDispatcher) {
                            source.readByteArray(
                                minOf(
                                    FILE_UPLOAD_CHUNK_BYTES.toLong(),
                                    file.size - index.toLong() * FILE_UPLOAD_CHUNK_BYTES,
                                ),
                            )
                        }
                        val data = Base64.encode(bytes)
                        written {
                            ottoRemoteDataSource.uploadFileChunk(
                                macId = macId,
                                id = file.id,
                                key = index.toString().padStart(CHUNK_KEY_DIGITS, '0'),
                                data = data,
                            )
                        }
                        // Best effort: rules older than it refuse it, and the upload goes on without it.
                        withTimeoutOrNull(TouchWait) {
                            safeCall { ottoRemoteDataSource.touchUpload(macId = macId, id = file.id) }
                        }
                        emit((index + 1).toFloat() / chunkCount)
                    }
                } finally {
                    source.close()
                }
            } catch (@Suppress("TooGenericExceptionCaught") failure: Throwable) {
                // Failed or cancelled: the upload's own node goes, best effort, and the chip's Retry starts a new id.
                withContext(NonCancellable) {
                    safeCall { ottoRemoteDataSource.withdrawUpload(macId = macId, id = file.id) }
                }
                throw failure
            }
        }
    }

    override suspend fun uploadPhotoTo(
        macId: String,
        photo: OttoPhoto,
    ): String {
        return upload(macId = macId, photos = listOf(photo)).single()
    }

    override suspend fun discardUpload(
        macId: String,
        id: String,
    ) {
        val _ = safeCall { ottoRemoteDataSource.withdrawUpload(macId = macId, id = id) }
    }

    /** Over the limit, or empty, a file is refused before anything is read or written. */
    private fun checkSize(file: OttoUpload) {
        if (file.size !in 1..OTTO_FILE_MAX_BYTES) {
            throw Failure(message = "The file is empty or over the 20 MB limit")
        }
    }

    /** The lowercase hex SHA-256 of the whole file, one streaming pass; fails when the file is not as big as it said. */
    private suspend fun hashOf(file: OttoUpload): String {
        return withContext(ioDispatcher) {
            val hashing = HashingSource.sha256(uriReader.open(file.uri))
            try {
                val sink = Buffer()
                var total = 0L
                while (total <= file.size) {
                    val read = hashing.read(sink, HASH_READ_BYTES) // TODO: Detekt [NamedArguments: This function call has 2 arguments. To call a function with more than 1 arguments you should set the name of each argument.]
                    if (read == -1L) {
                        break
                    }
                    total += read
                    sink.clear()
                }
                if (total != file.size) {
                    throw Failure(message = "The file is not as big as it said")
                }
                hashing.hash.hex()
            } finally {
                hashing.close()
            }
        }
    }

    /** One database write, tried a few times with a growing pause; throws once they are all used up. */
    private suspend fun written(write: suspend () -> Unit) {
        repeat(WRITE_ATTEMPTS) { attempt ->
            val isWritten = try {
                withTimeoutOrNull(ChunkWait) {
                    write()
                    true
                } ?: false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") failure: Exception) {
                false
            }
            if (isWritten) {
                return
            }
            if (attempt < WRITE_ATTEMPTS - 1) {
                delay(WRITE_BACKOFF * (attempt + 1))
            }
        }
        throw Failure(message = "The file was not sent")
    }

    override suspend fun discardFile(file: OttoUpload) {
        val macId = macId() ?: return
        val _ = safeCall { ottoRemoteDataSource.withdrawUpload(macId = macId, id = file.id) }
    }

    /** The computer of the Otto meant: a task's own, else the chat's. */
    private suspend fun macId(taskId: String? = null): String? {
        val keeping = taskId?.let { task ->
            withTimeoutOrNull(TaskWait) { safeCall { ottoRemoteDataSource.taskMacId(task).first() }.getOrNull() }
        }
        return keeping ?: withTimeoutOrNull(AssistantWait) { shownAssistant().filterNotNull().first() }?.macId
    }

    /** Each photo to `/uploads` before the command that names it; throws when one is not taken by the server in time. */
    private suspend fun upload(
        macId: String,
        photos: List<OttoPhoto>,
    ): List<String> {
        if (photos.isEmpty()) {
            return emptyList()
        }
        val deviceId = authSharedRepository.pairedDeviceId().first() ?: throw Failure(message = "Not paired")
        val ids = mutableListOf<String>()
        for (photo in photos) {
            val id = ottoRemoteDataSource.newUploadId()
            val upload = UploadDto(
                deviceId = deviceId,
                name = photo.name,
                mime = photo.mime,
                data = Base64.encode(photo.bytes),
                createdAt = serverClock.now(),
            )
            val isSent = withTimeoutOrNull(UploadWait) {
                ottoRemoteDataSource.upload(macId = macId, id = id, upload = upload)
            }
            ids += id
            if (isSent == null) {
                ids.forEach { sent ->
                    val _ = safeCall {
                        ottoRemoteDataSource.withdrawUpload(
                            macId = macId,
                            id = sent,
                        )
                    }
                }
                throw Failure(message = "The photo was not sent")
            }
        }
        return ids
    }

    private suspend fun moveMessages(deviceId: String) {
        ottoRemoteDataSource.messages(deviceId = deviceId).retried().collect { messages ->
            if (messages.isEmpty()) {
                return@collect
            }
            ottoDao.insertMessages(messages.map { (key, message) -> message.toOttoMessageEntity(key = key) })
            // Stored first: a deletion lost on the way only brings the message back, and insert skips it.
            val _ = safeCall { ottoRemoteDataSource.remove(deviceId = deviceId, ids = messages.keys) }
        }
    }

    private suspend fun keepOttoMac() {
        assistant().filterNotNull().collect { assistant -> ottoLocalDataSource.setOttoMacId(macId = assistant.macId) }
    }

    /** Each task keeps the hue the phone gave it the first time it came; a new one gets its own ([placeHues]). */
    private suspend fun keepTasks() {
        ottoRemoteDataSource.tasks().retried().collect { tasks ->
            val stored = ottoDao.allTasks().associateBy { task -> task.id }
            ottoDao.upsertTasks(
                tasks.map { (id, task) -> task.toOttoTaskEntity(id = id, hue = stored[id]?.hue ?: NO_HUE) }.placeHues(),
            )
        }
    }

    /** The Mac sweeps a card's node a day after its time; the phone's copy stays. */
    private suspend fun keepActions() {
        ottoRemoteDataSource.actions().retried().collect { actions ->
            if (actions.isNotEmpty()) {
                ottoDao.upsertActions(actions.map { (id, action) -> action.toOttoActionEntity(id = id) })
            }
        }
    }

    /**
     * The whole history on Otto's Mac, page by page, newest first, the first time the phone is paired with Otto
     * there; an attempt cut short is tried again on the next start, and what came already is skipped.
     */
    private suspend fun fetchHistory() {
        if (ottoLocalDataSource.isHistoryFetched()) {
            return
        }
        var before: String? = null
        do {
            val args = before?.let { id -> mapOf(BEFORE to id) }.orEmpty()
            val page = safeCall { command(name = CommandName.OttoHistory, args = args).output }
                .getOrNull()
                ?.toHistory()
                ?: return
            // A quiet entry is kept for its task's thread on the Mac only: no app shows it.
            ottoDao.insertMessages(
                page.messages.filterNot { entry -> entry.isQuiet }.map { entry -> entry.toOttoMessageEntity() },
            )
            before = page.before
        } while (before != null)
        ottoLocalDataSource.setHistoryFetched()
    }

    /** `null` from a Mac whose history this version cannot read: the backfill stops and is tried on the next start. */
    private fun String.toHistory(): ChatHistoryDto? {
        return try {
            ProtocolJson.decodeFromString(deserializer = ChatHistoryDto.serializer(), string = this)
        } catch (
            @Suppress("SwallowedException") unreadable: SerializationException,
        ) {
            null
        }
    }

    /** Refused: the phone is no longer the owner's, and auth's device sync unpairs it. */
    private fun <T> Flow<T>.retried(): Flow<T> {
        return retryWhen { error, _ ->
            val isRetried = error !is DatabaseException || !error.isPermissionDenied
            if (isRetried) {
                delay(RetryDelay)
            }
            isRetried
        }.catch { }
    }
}

private const val PHONE_ID = "phone-"
private const val PHONE = "phone"
private const val TEXT = "text"
private const val TASK_ID = "taskId"
private const val PROFILE = "profile"
private const val UPLOAD_IDS = "uploadIds"
private const val PHOTO_OPEN = "[photo: "
private const val PHOTO_CLOSE = "]"
private const val FILE_OPEN = "[file: "
private val ATTACHMENT_LINE = Regex("\\n*^\\[(photo|file): .+]$", RegexOption.MULTILINE) // TODO: Detekt [NamedArguments: This function call has 2 arguments. To call a function with more than 1 arguments you should set the name of each argument.]
private const val REPLY_TO_ID = "replyToId"
private const val REPLY_TO_TEXT = "replyToText"
private const val REPLY_TO_AUTHOR = "replyToAuthor"
private const val REPLY_TO_TASK_ID = "replyToTaskId"
private const val BEFORE = "before"
private const val ACTION_ID = "actionId"
private const val DIGEST = "digest"
private const val INPUTS = "inputs"
private val RetryDelay = 30.seconds
private val AssistantWait = 10.seconds
private val TaskWait = 5.seconds

/** A photo is up to 4 MB as base64. */
private val UploadWait = 30.seconds

/** One chunk write, or the meta: up to 350 000 characters. */
private val TouchWait = 5.seconds
private val ChunkWait = 30.seconds
private val WRITE_BACKOFF = 500.milliseconds
private const val WRITE_ATTEMPTS = 3
private const val CHUNK_KEY_DIGITS = 3
private const val NAME_MAX = 200
private const val MIME_MAX = 100
private const val HASH_READ_BYTES = 65_536L

/**
 * The Ottos the chat may be with: a local Otto is its computer's alone — its node holds its state only, its chat never
 * leaves that computer — so it is never one of them, nor the latest heard.
 */
private fun List<AssistantDto>.managing(): List<AssistantDto> {
    return filterNot(AssistantDto::isLocal)
}

/** Each local Otto's state, by its computer. */
private fun List<AssistantDto>.localStates(): Map<String, OttoSharedLocal> {
    return filter(AssistantDto::isLocal).associate { assistant -> assistant.macId to assistant.toLocal() }
}
