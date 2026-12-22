package io.thernal.otto.core.storage.impl.data.preferences

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class JvmStorageDirectoryTest {
    @Test
    fun `on macOS the data is under Application Support`() {
        val directory = jvmStorageDirectory(
            app = "Notes",
            system = "Mac OS X",
            home = "/Users/a",
            environment = { null },
        )

        assertEquals("/Users/a/Library/Application Support/Notes/storage", directory.path)
    }

    @Test
    fun `on Windows the data is under APPDATA`() {
        val directory = jvmStorageDirectory(
            app = "Notes",
            system = "Windows 11",
            home = "/h",
            environment = { name -> "/h/AppData/Roaming".takeIf { name == "APPDATA" } },
        )

        assertEquals("/h/AppData/Roaming/Notes/storage", directory.path)
    }

    @Test
    fun `elsewhere the data follows XDG and falls back to the local share`() {
        val xdg = jvmStorageDirectory(
            app = "Notes",
            system = "Linux",
            home = "/home/a",
            environment = { name -> "/data".takeIf { name == "XDG_DATA_HOME" } },
        )
        val plain = jvmStorageDirectory(
            app = "Notes",
            system = "Linux",
            home = "/home/a",
            environment = { null },
        )

        assertEquals("/data/Notes/storage", xdg.path)
        assertEquals("/home/a/.local/share/Notes/storage", plain.path)
    }

    @Test
    fun `an app without a name has no directory`() {
        assertFailsWith<IllegalArgumentException> { jvmStorageDirectory(app = " ") }
    }
}
