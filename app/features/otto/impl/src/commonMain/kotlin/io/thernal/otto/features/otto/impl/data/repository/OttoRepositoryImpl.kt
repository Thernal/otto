package io.thernal.otto.features.otto.impl.data.repository

import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.firebase.database.api.data.DatabaseException
import io.thernal.otto.core.protocol.AssistantDto
import io.thernal.otto.features.otto.api.domain.model.OttoSharedLocal
import io.thernal.otto.features.otto.impl.data.mapper.toLocal
import io.thernal.otto.core.protocol.ChatHistoryDto
import io.thernal.otto.core.protocol.FILE_UPLOAD_CHUNK_BYTES
import io.thernal.otto.core.protocol.FileUploadDto
import io.thernal.otto.core.protocol.UploadDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.features.otto.impl.domain.model.OTTO_FILE_MAX_BYTES
import io.thernal.otto.features.otto.impl.data.source.OttoUriReader
import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.otto.impl.data.mapper.toOttoAssistant
import io.thernal.otto.features.otto.impl.data.mapper.toOttoManager
import io.thernal.otto.features.otto.impl.data.mapper.toOttoMessage
import io.thernal.otto.features.otto.impl.data.mapper.toOttoMessageEntity
import io.thernal.otto.features.otto.impl.data.source.OttoDao
import io.thernal.otto.features.otto.impl.data.source.OttoLocalDataSource
import io.thernal.otto.features.otto.impl.data.source.OttoRemoteDataSource
import io.thernal.otto.features.otto.impl.domain.model.OttoAssistant
import io.thernal.otto.features.otto.impl.domain.model.OttoUpload
import io.thernal.otto.features.otto.impl.domain.model.OttoManager
import io.thernal.otto.features.otto.impl.domain.model.OttoPhoto
import io.thernal.otto.features.otto.impl.domain.repository.OttoRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import okio.buffer
import okio.HashingSource
import okio.Buffer
import kotlin.io.encoding.Base64
import kotlin.time.Duration.Companion.milliseconds
import io.thernal.otto.core.platform.api.domain.ServerClock
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

@Suppress("TooManyFunctions") // The chat's reads and search, its commands, the action cards and the sync's parts.
class OttoRepositoryImpl(
    private val authSharedRepository: AuthSharedRepository,
    private val commandSharedRepository: CommandSharedRepository,
    private val ottoRemoteDataSource: OttoRemoteDataSource,
    private val ottoLocalDataSource: OttoLocalDataSource,
    private val ottoDao: OttoDao,
    private val uriReader: OttoUriReader,
    private val clock: Clock = Clock.System,
    private val serverClock: ServerClock = ServerClock { clock.now().toEpochMilliseconds() },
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

    /** How many main chats wait on the owner, by manager: a profile's chat waits when its newest word asks. */
    private fun waiting(): Flow<Map<String, Int>> {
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

    override suspend fun interrupt() {
        command(name = CommandName.OttoInterrupt, args = emptyMap())
    }

    override suspend fun renew() {
        command(name = CommandName.OttoRenew, args = emptyMap())
    }

    override suspend fun sync() {
        authSharedRepository.pairedDeviceId().collectLatest { deviceId ->
            if (deviceId != null) {
                coroutineScope {
                    launch { moveMessages(deviceId = deviceId) }
                    launch { keepOttoMac() }
                    launch { fetchHistory() }
                }
            }
        }
    }

    /** Throws unless Otto's Mac ran it. */
    private suspend fun command(
        name: CommandName,
        args: Map<String, String>,
    ): CommandOutcome.Done {
        val outcome = macId()?.let { mac -> commandSharedRepository.run(macId = mac, name = name, args = args) }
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

    private suspend fun macId(): String? {
        return withTimeoutOrNull(AssistantWait) { shownAssistant().filterNotNull().first() }?.macId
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

private const val BEFORE = "before"
private val RetryDelay = 30.seconds
private val AssistantWait = 10.seconds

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
