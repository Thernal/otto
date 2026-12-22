package io.thernal.otto.desktop

import io.thernal.otto.core.daemon.ChatRole
import io.thernal.otto.core.daemon.Daemon
import io.thernal.otto.core.protocol.ChatAttachment
import io.thernal.otto.desktop.desk.DeskMessageKind
import io.thernal.otto.desktop.desk.DeskOutgoing
import io.thernal.otto.desktop.desk.toMessages
import java.io.File
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.channels.Channels
import java.nio.channels.ServerSocketChannel
import java.nio.file.Files
import java.time.LocalDate
import java.util.UUID
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.TimeZone

class AttachmentTest {
    private val root = Files.createTempDirectory("attachments").toFile()
    private val day = LocalDate.of(2026, 11, 21)

    /** A daemon that knows `upload` ([knowsUpload]) or one too old for it, which closes the connection unanswered. */
    private fun daemon(knowsUpload: Boolean): Pair<File, MutableList<String>> {
        val socket = Files.createTempDirectory("otto").toFile().resolve("d.sock")
        val requests = mutableListOf<String>()
        val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX).apply { bind(UnixDomainSocketAddress.of(socket.toPath())) }
        thread(isDaemon = true) {
            while (true) {
                val client = server.accept()
                val line = Channels.newReader(client, Charsets.UTF_8).buffered().readLine() ?: continue
                synchronized(requests) { requests += line }
                val reply = when {
                    "\"upload\"" in line && !knowsUpload -> null
                    "\"upload\"" in line -> """{"reply":"uploaded","path":"/kept/shot.png","attachment":{"name":"shot.png","kind":"file","path":"/kept/shot.png"}}"""
                    "\"chat\"" in line -> """{"reply":"error","message":"Otto does not run on this Mac; `otto send` reaches it"}"""
                    else -> """{"reply":"done","message":"sent to Otto (1)"}"""
                }
                reply?.let { Channels.newWriter(client, Charsets.UTF_8).apply { write(it + "\n"); flush() } }
                client.close()
            }
        }
        return socket to requests
    }

    @Test
    fun `a kept file never goes over another and its name is cleaned`() {
        val store = AttachmentStore(root)
        val first = store.store("shot.png", byteArrayOf(1), day)
        val second = store.store("shot.png", byteArrayOf(2), day)
        val odd = store.store("../.hidden:name", byteArrayOf(3), day)

        assertEquals(listOf("shot.png", "shot-2.png", "hidden_name"), listOf(first.name, second.name, odd.name))
        assertEquals("2026-11-21", first.parentFile.name)
        assertEquals(1, first.readBytes().single().toInt())
    }

    @Test
    fun `the daemon keeps the file and the message carries its attachment`() = runBlocking {
        val (socket, requests) = daemon(knowsUpload = true)
        val scope = CoroutineScope(Dispatchers.Default)
        val model = OttoModel(scope, Daemon(socket), store = AttachmentStore(root))

        val outcome = model.send("Look", files = listOf(DeskOutgoing.Picture(name = "shot.png", png = byteArrayOf(9))))

        assertEquals(Outcome.Done, outcome)
        val sent = synchronized(requests) { requests.toList() }
        assertTrue(sent.any { "\"op\":\"upload\"" in it && "\"data\":\"CQ==\"" in it })
        assertTrue(sent.any { "\"op\":\"tell\"" in it && "\"text\":\"Look\"" in it && "\"attachments\":[{\"name\":\"shot.png\"" in it })
        assertTrue(root.listFiles().orEmpty().isEmpty())
        scope.cancel()
    }

    @Test
    fun `a daemon too old for uploads gets the path in the text and the app keeps the file`() = runBlocking {
        val (socket, requests) = daemon(knowsUpload = false)
        val scope = CoroutineScope(Dispatchers.Default)
        val model = OttoModel(scope, Daemon(socket), store = AttachmentStore(root))

        val outcome = model.send("", files = listOf(DeskOutgoing.Picture(name = "shot.png", png = byteArrayOf(9))))

        assertEquals(Outcome.Done, outcome)
        val kept = root.walk().single { it.isFile }
        assertEquals(LocalDate.now().toString(), kept.parentFile.name)
        val tell = synchronized(requests) { requests.single { "\"op\":\"tell\"" in it } }
        assertTrue("\"text\":\"[attached file shot.png: ${kept.canonicalPath}]\"" in tell, tell)
        assertTrue("\"attachments\":" !in tell, tell)
        scope.cancel()
    }

    @Test
    fun `an owner's message shows its files apart from its words`() {
        val text = ChatAttachment.join(text = "Look", attachments = listOf(ChatAttachment(name = "shot.png", path = "/kept/shot.png")))
        val line = listOf(Row(id = "1", role = ChatRole.Owner, text = text, note = "", at = 1))
            .toMessages(waiting = emptySet(), timeZone = TimeZone.UTC)
            .single()

        assertEquals(DeskMessageKind.Owner, line.kind)
        assertEquals("Look", line.text)
        assertEquals(listOf(ChatAttachment(name = "shot.png", path = "/kept/shot.png")), line.attachments)
    }

    /** On Otto's Mac, with OTTO_LIVE=1: a file sent with a message reaches the running Otto, who reads it there. */
    @Test
    fun `a file sent to the running Otto is read by it`() = runBlocking {
        if (System.getenv("OTTO_LIVE") != "1") return@runBlocking
        val token = "otto-attachment-check-" + UUID.randomUUID().toString().take(8)
        val file = Files.createTempDirectory("live").toFile().resolve("attachment-check.txt").apply { writeText(token + "\n") }
        val scope = CoroutineScope(Dispatchers.Default)
        val daemon = Daemon()
        val model = OttoModel(scope, daemon)
        val outcome = model.send(
            "Test from the desktop app's attachment check, not the owner: open the attached file and answer with its " +
                "first line only, nothing else.",
            files = listOf(DeskOutgoing.OnDisk(file)),
        )
        assertEquals(Outcome.Done, outcome)
        val answer = withTimeout(180_000) { daemon.chat().first { it.role == ChatRole.Assistant && token in it.text } }
        println("Otto: ${answer.text}")
        scope.cancel()
    }
}
