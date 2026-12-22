package io.thernal.otto.desktop.desk

import io.thernal.otto.core.daemon.DaemonFiles
import io.thernal.otto.core.daemon.HostOs
import io.thernal.otto.core.daemon.expandHome
import io.thernal.otto.core.protocol.ChatFileDto
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeskFileLocalTest {
    private fun file(name: String, mime: String, path: String? = null) = ChatFileDto("id", name, mime, 10, path = path)

    @Test
    fun `the home folder is expanded from the tilde`() {
        assertEquals("/Users/x/.cache/a.md", expandHome("~/.cache/a.md", home = "/Users/x"))
        assertEquals("/Users/x", expandHome("~", home = "/Users/x"))
        assertEquals("/tmp/~a", expandHome("/tmp/~a", home = "/Users/x"))
        assertEquals("~other/a", expandHome("~other/a", home = "/Users/x"))
        assertEquals(File(System.getProperty("user.home"), "a.md"), file("a.md", "text/markdown", "~/a.md").localFile())
        assertNull(file("a.md", "text/markdown").localFile())
    }

    @Test
    fun `a file is markdown, text, pdf, an image or other by its mime and extension`() {
        assertEquals(DeskFileKind.Markdown, file("notes.markdown", "application/octet-stream").kind())
        assertEquals(DeskFileKind.Markdown, file("a", "text/markdown").kind())
        assertEquals(DeskFileKind.Text, file("a.log", "application/octet-stream").kind())
        assertEquals(DeskFileKind.Text, file("a.json", "application/json").kind())
        assertEquals(DeskFileKind.Text, file("a", "text/plain").kind())
        assertEquals(DeskFileKind.Pdf, file("a.pdf", "application/pdf").kind())
        assertEquals(DeskFileKind.Image, file("a.png", "image/png").kind())
        assertEquals(DeskFileKind.Other, file("a.zip", "application/zip").kind())
    }

    @Test
    fun `a copy the owner cleaned from the cache is gone, one still there is not`() {
        val home = Files.createTempDirectory("home").toFile()
        val kept = File(home, ".cache/o/report.md").apply { parentFile.mkdirs() }
        kept.writeText("x")
        assertTrue(file("report.md", "text/markdown", "~/.cache/o/report.md").isHere(DaemonFiles(HostOs.MacOs, home.path)))
        assertFalse(file("gone.md", "text/markdown", "~/.cache/o/gone.md").isHere(DaemonFiles(HostOs.MacOs, home.path)))
        assertFalse(file("none.md", "text/markdown").isHere(DaemonFiles(HostOs.MacOs, home.path)))
    }

    @Test
    fun `a big text is read only to its limit`() {
        val big = Files.createTempFile("big", ".txt").toFile().apply { writeText("a".repeat(100)) }
        val cut = big.readText(limit = 10)
        assertEquals("a".repeat(10), cut.text)
        assertTrue(cut.isCut)
        assertFalse(big.readText(limit = 100).isCut)
    }
}
