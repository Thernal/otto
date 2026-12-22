package io.thernal.otto.desktop

import io.thernal.otto.core.daemon.ChatEntry
import io.thernal.otto.core.daemon.ChatPage
import io.thernal.otto.core.daemon.ChatReplyTo
import io.thernal.otto.core.daemon.ChatRole
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.Json

class DesktopTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `a chat entry of the daemon's archive is read with its task`() {
        val line = """{"id":"1794861721883-0000","role":"assistant","text":"Done.","taskId":"-P6a","at":1794861721883}"""
        val entry = json.decodeFromString(ChatEntry.serializer(), line)
        assertEquals(ChatRole.Assistant, entry.role)
        assertEquals("task", entry.toRow().note)
    }

    @Test
    fun `an owner's entry from the terminal names its place`() {
        val line = """{"id":"1-0000","role":"owner","text":"Salam","source":"terminal","at":1}"""
        assertEquals("terminal", json.decodeFromString(ChatEntry.serializer(), line).toRow().note)
    }

    @Test
    fun `an entry that answers a message carries the quote to its row, one that does not has none`() {
        val line = """{"id":"2-0000","role":"owner","text":"Bunu da","at":2,"replyTo":{"messageId":"1-0000","text":"Which screens?","author":"otto","taskId":"t1"}}"""
        val row = json.decodeFromString(ChatEntry.serializer(), line).toRow()
        assertEquals(ChatReplyTo("1-0000", "Which screens?", "otto", "t1"), row.replyTo)
        val plain = """{"id":"3-0000","role":"owner","text":"Salam","at":3}"""
        assertEquals(null, json.decodeFromString(ChatEntry.serializer(), plain).replyTo)
        assertEquals(null, json.decodeFromString(ChatEntry.serializer(), """{"id":"4","role":"owner","text":"x","at":4,"replyTo":{"messageId":"1","text":"y","author":"robot"}}""").replyTo?.taskId)
    }

    @Test
    fun `reports come oldest first and only markdown`() {
        val folder = Files.createTempDirectory("inbox").toFile()
        folder.resolve("20261117-0930.md").writeText("second\n")
        folder.resolve("20261117-0900.md").writeText("first")
        folder.resolve("notes.txt").writeText("not a report")
        assertEquals(listOf("first", "second"), Reports(folder).all().map(Report::text))
    }

    private val withFile = """{"id":"2-0000","role":"assistant","text":"📎 report.md (2 KB)","file":{"fileId":"f1","name":"report.md",""" +
        """"mime":"text/markdown","size":2048,"title":"The week","path":"~/.cache/otto-work/outgoing/2026-11-21/report.md"},"at":2}"""

    @Test
    fun `a chat entry of the stream carries its file, and one without has none`() {
        val entry = json.decodeFromString(ChatEntry.serializer(), withFile)
        assertEquals("f1", entry.file?.fileId)
        assertEquals("The week", entry.file?.title)
        assertEquals("~/.cache/otto-work/outgoing/2026-11-21/report.md", entry.toRow().file?.path)
        val plain = json.decodeFromString(ChatEntry.serializer(), """{"id":"1-0000","role":"assistant","text":"Hi","at":1}""")
        assertNull(plain.file)
        assertNull(plain.toRow().file)
    }

    @Test
    fun `an ottoHistory page carries files on some of its messages`() {
        val page = json.decodeFromString(ChatPage.serializer(), """{"messages":[$withFile,{"id":"3-0000","role":"owner","text":"ok","at":3}],"before":"2-0000"}""")
        assertEquals(listOf("report.md", null), page.messages.map { it.file?.name })
        assertEquals("2-0000", page.before)
    }
}
