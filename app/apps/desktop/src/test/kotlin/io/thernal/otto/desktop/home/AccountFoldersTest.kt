package io.thernal.otto.desktop.home

import io.thernal.otto.core.daemon.OttoInstance
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AccountFoldersTest {
    private val home = createTempDirectory("accounts").toFile()

    @AfterTest
    fun remove() {
        home.deleteRecursively()
    }

    @Test
    fun `the owner's list comes first, with folders of any name, each folder once`() {
        listOf(".claude", ".claude-work", "own/claude", ".config/otto").forEach { File(home, it).mkdirs() }
        assertEquals(setOf(File(home, ".claude"), File(home, ".claude-work")), accountFolders(home).toSet())
        File(home, ".config/otto/daemon.json")
            .writeText("""{"accounts":{"job":"~/own/claude","personal":"~/.claude","gone":"~/gone"}}""")
        val folders = accountFolders(home)
        assertEquals(listOf(File(home, "own/claude"), File(home, ".claude"), File(home, ".claude-work")), folders)
    }

    @Test
    fun `a second Otto has only the accounts its own list names`() {
        listOf(".claude", ".claude-work", ".config/otto-2").forEach { File(home, it).mkdirs() }
        val second = OttoInstance("2")
        assertEquals(emptyList(), accountFolders(home, second))
        File(home, ".config/otto-2/daemon.json").writeText("""{"accounts":{"work":"~/.claude-work"}}""")
        assertEquals(listOf(File(home, ".claude-work")), accountFolders(home, second))
    }

    @Test
    fun `the default folder runs with no variable set`() {
        assertEquals("env -u CLAUDE_CONFIG_DIR claude", claudeCommand(File(home, ".claude"), home))
        assertEquals("CLAUDE_CONFIG_DIR='/h/it'\\''s' claude", claudeCommand(File("/h/it's"), home))
    }
}
