package io.thernal.otto.features.otto.impl.data.repository

import io.thernal.otto.core.firebase.database.testing.FakeRealtimeDatabase
import io.thernal.otto.core.protocol.FILE_CHUNK_BYTES
import io.thernal.otto.core.protocol.FileDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.features.otto.impl.data.source.FakeOttoDao
import io.thernal.otto.features.otto.impl.data.source.FakeOttoFileStorage
import io.thernal.otto.features.otto.impl.data.source.OttoLog
import io.thernal.otto.features.otto.impl.domain.model.OttoFileOpening
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OttoFileRepositoryImplTest {
    private val database = FakeRealtimeDatabase()
    private val dao = FakeOttoDao()
    private val storage = FakeOttoFileStorage()
    private val warnings = mutableListOf<String>()
    private val repository = OttoFileRepositoryImpl(
        realtimeDatabase = database,
        ottoDao = dao,
        storage = storage,
        log = OttoLog { message -> warnings += message },
    )

    @Test
    fun `it reads the node and every chunk by its path and saves and records and then deletes both nodes`() = runTest {
        val content = ByteString.of(*ByteArray(FILE_CHUNK_BYTES + 10) { index -> (index % BYTE_RANGE).toByte() })
        put(content = content, chunks = 2)

        val steps = repository.open(FILE_ID).toList()

        val path = "/otto-files/$FILE_ID/report.md"
        assertEquals(
            expected = listOf(
                OttoFileOpening.Downloading(done = 0, total = 2),
                OttoFileOpening.Downloading(done = 1, total = 2),
                OttoFileOpening.Downloading(done = 2, total = 2),
                OttoFileOpening.Saved(path = path),
            ),
            actual = steps,
        )
        assertEquals(expected = content, actual = storage.files[path])
        assertEquals(expected = path, actual = dao.file(fileId = FILE_ID)?.path)
        assertNull(database.get("files/$FILE_ID"))
        assertNull(database.get("fileData/$FILE_ID/0"))
        assertNull(database.get("fileData/$FILE_ID/1"))
        assertEquals(expected = setOf(FILE_ID), actual = repository.savedIds().first())
    }

    @Test
    fun `a copy on the phone is opened with no read`() = runTest {
        val content = "# Report".encodeUtf8()
        put(content = content, chunks = 1)
        repository.open(FILE_ID).toList()
        database.deny("files")

        val steps = repository.open(FILE_ID).toList()

        assertEquals(expected = listOf(OttoFileOpening.Saved(path = "/otto-files/$FILE_ID/report.md")), actual = steps)
        assertEquals(expected = 1, actual = storage.saves)
    }

    @Test
    fun `a file whose node is gone is gone and nothing is deleted or saved`() = runTest {
        database.set(path = "fileData/other/0", value = JsonPrimitive("AAAA"))

        val steps = repository.open(FILE_ID).toList()

        assertEquals(expected = listOf(OttoFileOpening.Gone), actual = steps)
        assertEquals(expected = 0, actual = storage.saves)
        assertEquals(expected = JsonPrimitive("AAAA"), actual = database.get("fileData/other/0"))
    }

    @Test
    fun `a size that differs is corrupt and nothing is saved or deleted`() = runTest {
        val content = "# Report".encodeUtf8()
        put(content = content, chunks = 1, size = content.size.toLong() + 1)

        val steps = repository.open(FILE_ID).toList()

        assertIs<OttoFileOpening.Corrupt>(steps.last())
        assertNothingTaken()
    }

    @Test
    fun `a hash that differs is corrupt and nothing is saved or deleted`() = runTest {
        val content = "# Report".encodeUtf8()
        put(content = content, chunks = 1, sha256 = "0".repeat(SHA_LENGTH))

        val steps = repository.open(FILE_ID).toList()

        assertIs<OttoFileOpening.Corrupt>(steps.last())
        assertNothingTaken()
    }

    @Test
    fun `a failed delete after a good save is logged and the file opens`() = runTest {
        val content = "# Report".encodeUtf8()
        put(content = content, chunks = 1)
        // The reads pass; only the write that deletes is refused.
        val refusing = OttoFileRepositoryImpl(
            realtimeDatabase = RefusingDelete(database),
            ottoDao = dao,
            storage = storage,
            log = OttoLog { message -> warnings += message },
        )

        val steps = refusing.open(FILE_ID).toList()

        assertIs<OttoFileOpening.Saved>(steps.last())
        assertEquals(expected = 1, actual = warnings.size)
        assertTrue(warnings.single().contains(FILE_ID))
    }

    @Test
    fun `an unreadable database fails the open`() = runTest {
        database.deny("files")

        assertFailsWith<Exception> { repository.open(FILE_ID).toList() }
    }

    @Test
    fun `the saved copy reads as text`() = runTest {
        put(content = "# Report".encodeUtf8(), chunks = 1)
        repository.open(FILE_ID).toList()

        assertEquals(expected = "# Report", actual = repository.saved(fileId = FILE_ID)?.text)
        assertNull(repository.saved(fileId = "other"))
    }

    private suspend fun assertNothingTaken() {
        assertEquals(expected = 0, actual = storage.saves)
        assertNull(dao.file(fileId = FILE_ID))
        assertTrue(database.get("files/$FILE_ID") != null)
        assertTrue(database.get("fileData/$FILE_ID/0") != null)
    }

    private suspend fun put(
        content: ByteString,
        chunks: Int,
        size: Long = content.size.toLong(),
        sha256: String = content.sha256().hex(),
    ) {
        val meta = FileDto(
            macId = "mac",
            mac = "Mac",
            name = "report.md",
            mime = "text/markdown",
            size = size,
            sha256 = sha256,
            chunks = chunks,
            createdAt = 1,
            expiresAt = 2,
        )
        database.set(path = "files/$FILE_ID", value = ProtocolJson.encodeToJsonElement(FileDto.serializer(), meta))
        for (index in 0 until chunks) {
            val from = index * FILE_CHUNK_BYTES
            val part = content.substring(from, minOf(from + FILE_CHUNK_BYTES, content.size))
            database.set(path = "fileData/$FILE_ID/$index", value = JsonPrimitive(part.base64()))
        }
    }

    private companion object {
        const val FILE_ID = "-file1"
        const val BYTE_RANGE = 251
        const val SHA_LENGTH = 64
    }
}
