package io.thernal.otto.features.sessions.impl.data.source

import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.features.sessions.impl.data.model.HistoryDto
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import okio.FileSystem
import okio.IOException
import okio.Path

/**
 * One JSON file a session, `root/{macId}/{sessionId}.json`, read and written on [dispatcher]. At most [MAX_SESSIONS]
 * are kept: past them the ones written longest ago go. [fileSystem] is the platform's own, `FileSystem.SYSTEM`, which
 * common code cannot name.
 */
class HistoryLocalDataSourceImpl(
    private val root: Path,
    private val fileSystem: FileSystem,
    private val dispatcher: CoroutineDispatcher,
) : HistoryLocalDataSource {
    override suspend fun read(
        macId: String,
        sessionId: String,
    ): HistoryDto? = withContext(dispatcher) {
        val file = file(macId = macId, sessionId = sessionId)
        try {
            fileSystem.read(file) { readUtf8() }.let { text ->
                ProtocolJson.decodeFromString(deserializer = HistoryDto.serializer(), string = text)
            }
        } catch (_: IOException) {
            null
        } catch (_: SerializationException) {
            null
        }
    }

    override suspend fun write(
        macId: String,
        sessionId: String,
        history: HistoryDto,
    ) = withContext(dispatcher) {
        val file = file(macId = macId, sessionId = sessionId)
        val text = ProtocolJson.encodeToString(serializer = HistoryDto.serializer(), value = history)
        try {
            file.parent?.let(fileSystem::createDirectories)
            fileSystem.write(file) { writeUtf8(text) }
            prune()
        } catch (_: IOException) {
            // A history not kept is read from the computer again; nothing to tell.
        }
    }

    private fun file(
        macId: String,
        sessionId: String,
    ): Path {
        return root / macId.safe() / "${sessionId.safe()}$JSON"
    }

    /** The files past [MAX_SESSIONS], the ones written longest ago first, deleted. */
    private fun prune() {
        val files = fileSystem.listRecursively(root).filter { path -> path.name.endsWith(JSON) }.toList()
        if (files.size <= MAX_SESSIONS) {
            return
        }
        files.sortedBy { path -> fileSystem.metadataOrNull(path)?.lastModifiedAtMillis ?: 0L }
            .take(files.size - MAX_SESSIONS)
            .forEach(fileSystem::delete)
    }

    /** [this] as a file's name: what is not a letter, a digit, `-` or `_` becomes `_`. */
    private fun String.safe(): String {
        return map { char ->
            if (char.isLetterOrDigit() || char == '-' || char == '_') {
                char
            } else {
                '_'
            }
        }.joinToString(separator = "")
    }

    private companion object {
        const val JSON = ".json"
        const val MAX_SESSIONS = 100
    }
}
