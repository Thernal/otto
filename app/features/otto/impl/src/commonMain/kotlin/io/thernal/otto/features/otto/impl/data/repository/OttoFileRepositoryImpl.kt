package io.thernal.otto.features.otto.impl.data.repository

import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase
import io.thernal.otto.core.protocol.FILE_CHUNK_BYTES
import io.thernal.otto.core.protocol.FileDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.features.otto.api.domain.model.OttoHandedFile
import io.thernal.otto.features.otto.impl.data.mapper.toOttoHandedFile
import io.thernal.otto.features.otto.impl.data.model.OttoFileEntity
import io.thernal.otto.features.otto.impl.data.source.OttoDao
import io.thernal.otto.features.otto.impl.data.source.OttoFileStorage
import io.thernal.otto.features.otto.impl.data.source.OttoLog
import io.thernal.otto.features.otto.impl.domain.model.OttoFileOpening
import io.thernal.otto.features.otto.impl.domain.model.OttoSavedFile
import io.thernal.otto.features.otto.impl.domain.repository.OttoFileRepository
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import okio.Buffer
import okio.ByteString
import okio.ByteString.Companion.decodeBase64

class OttoFileRepositoryImpl(
    private val realtimeDatabase: RealtimeDatabase,
    private val ottoDao: OttoDao,
    private val storage: OttoFileStorage,
    private val log: OttoLog,
    private val clock: Clock = Clock.System,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : OttoFileRepository {
    override fun handed(): Flow<List<OttoHandedFile>> {
        return ottoDao.observeHanded(limit = HANDED_MOST).map { messages ->
            messages.mapNotNull { message -> message.toOttoHandedFile() }.distinctBy { file -> file.fileId }
        }
    }

    override suspend fun handedIn(messageId: String): OttoHandedFile? {
        val stored = ottoDao.message(id = messageId)
        if (stored != null) {
            return stored.toOttoHandedFile()
        }
        return withTimeoutOrNull(ArrivesWithin) {
            handed().mapNotNull { files -> files.firstOrNull { file -> file.messageId == messageId } }.first()
        }
    }

    override fun savedIds(): Flow<Set<String>> {
        return ottoDao.observeFiles().map { files -> files.map { file -> file.fileId }.toSet() }
    }

    override fun open(fileId: String): Flow<OttoFileOpening> {
        return flow {
            val copy = ottoDao.file(fileId = fileId)?.path?.takeIf { path -> storage.exists(path) }
            val meta = if (copy == null) {
                meta(fileId = fileId)
            } else {
                null
            }
            when {
                copy != null -> emit(OttoFileOpening.Saved(path = copy))
                meta == null -> emit(OttoFileOpening.Gone)
                !meta.isPlausible() -> emit(OttoFileOpening.Corrupt)
                else -> download(fileId = fileId, meta = meta)
            }
        }.flowOn(ioDispatcher)
    }

    /** Checks the whole before keeping it; what is kept is deleted from the database last. */
    private suspend fun FlowCollector<OttoFileOpening>.download(
        fileId: String,
        meta: FileDto,
    ) {
        val whole = readChunks(fileId = fileId, meta = meta) ?: return
        if (whole.size.toLong() != meta.size || whole.sha256().hex() != meta.sha256) {
            emit(OttoFileOpening.Corrupt)
            return
        }
        val path = storage.save(fileId = fileId, name = meta.name, bytes = whole)
        ottoDao.upsertFile(
            OttoFileEntity(fileId = fileId, path = path, savedAt = clock.now().toEpochMilliseconds()),
        )
        emit(OttoFileOpening.Saved(path = path))
        takeFromDatabase(fileId = fileId)
    }

    /** The chunks joined; `null` after emitting why not — [OttoFileOpening.Gone] or [OttoFileOpening.Corrupt]. */
    private suspend fun FlowCollector<OttoFileOpening>.readChunks(
        fileId: String,
        meta: FileDto,
    ): ByteString? {
        emit(OttoFileOpening.Downloading(done = 0, total = meta.chunks))
        val bytes = Buffer()
        for (index in 0 until meta.chunks) {
            val chunk = chunk(fileId = fileId, index = index)
            if (chunk == null) {
                emit(OttoFileOpening.Gone)
                return null
            }
            val decoded = chunk.decodeBase64()
            if (decoded == null || decoded.size > FILE_CHUNK_BYTES) {
                emit(OttoFileOpening.Corrupt)
                return null
            }
            bytes.write(decoded)
            emit(OttoFileOpening.Downloading(done = index + 1, total = meta.chunks))
        }
        return bytes.readByteString()
    }

    override suspend fun saved(fileId: String): OttoSavedFile? {
        val path = ottoDao.file(fileId = fileId)?.path ?: return null
        return withContext(ioDispatcher) {
            storage.head(path = path, limit = TEXT_BYTES)?.let { head ->
                OttoSavedFile(path = path, text = head.bytes.utf8(), isCut = head.isCut)
            }
        }
    }

    /** `null` when no node holds the file. */
    private suspend fun meta(fileId: String): FileDto? {
        val node = realtimeDatabase.get(path = "files/$fileId") ?: return null
        return try {
            ProtocolJson.decodeFromJsonElement(deserializer = FileDto.serializer(), element = node)
        } catch (
            @Suppress("SwallowedException") unreadable: SerializationException,
        ) {
            throw Failure(message = "The file's node cannot be read")
        }
    }

    /** One chunk by its own path: the database takes the keys `0`, `1`… of a whole node for an array. */
    private suspend fun chunk(
        fileId: String,
        index: Int,
    ): String? {
        return (realtimeDatabase.get(path = "fileData/$fileId/$index") as? JsonPrimitive)
            ?.takeIf { value -> value.isString }
            ?.content
    }

    /** Both nodes in one write — the rules let the owner delete them, not write them; a failure only leaves them. */
    private suspend fun takeFromDatabase(fileId: String) {
        val isDeleted = safeCall {
            withTimeoutOrNull(DELETE_TIMEOUT) {
                realtimeDatabase.update(
                    path = "",
                    values = mapOf("files/$fileId" to JsonNull, "fileData/$fileId" to JsonNull),
                )
            }
        }
        if (isDeleted.getOrNull() == null) {
            log.warn("File $fileId was saved but its nodes were not deleted")
        }
    }

    private fun FileDto.isPlausible(): Boolean {
        val needed = (size + FILE_CHUNK_BYTES - 1) / FILE_CHUNK_BYTES
        return size in 1..MAX_BYTES && chunks.toLong() == needed
    }
}

private val DELETE_TIMEOUT = 10.seconds
private const val TEXT_BYTES = 524_288
private const val MAX_BYTES = 20_971_520L

/** The files listed, at most. */
private const val HANDED_MOST = 200
private val ArrivesWithin = 2.seconds
