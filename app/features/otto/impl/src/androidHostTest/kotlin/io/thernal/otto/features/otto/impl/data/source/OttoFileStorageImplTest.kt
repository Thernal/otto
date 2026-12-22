package io.thernal.otto.features.otto.impl.data.source

import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path.Companion.toPath
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OttoFileStorageImplTest {
    private val root = Files.createTempDirectory("otto-files").toString().toPath()
    private val storage = OttoFileStorageImpl(root = root, fileSystem = FileSystem.SYSTEM)

    @AfterTest
    fun clean() {
        FileSystem.SYSTEM.deleteRecursively(root)
    }

    @Test
    fun `a file is saved in a folder of its own, under a name that stays there`() {
        val path = storage.save(fileId = "-f1", name = "../notes.txt", bytes = "hello".encodeUtf8())

        assertEquals(expected = "$root/-f1/notes.txt", actual = path)
        assertTrue(storage.exists(path))
        assertEquals(expected = "hello", actual = storage.head(path = path, limit = 10)?.bytes?.utf8())
    }

    @Test
    fun `the head stops at the limit and says more follows`() {
        val path = storage.save(fileId = "-f1", name = "long.txt", bytes = "0123456789".encodeUtf8())

        val head = storage.head(path = path, limit = 4)

        assertEquals(expected = "0123", actual = head?.bytes?.utf8())
        assertTrue(head?.isCut == true)
        assertFalse(storage.head(path = path, limit = 10)?.isCut == true)
    }

    @Test
    fun `a missing copy has no head`() {
        assertFalse(storage.exists("$root/none"))
        assertNull(storage.head(path = "$root/none", limit = 4))
    }
}
