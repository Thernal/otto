package io.thernal.otto.desktop

import io.thernal.otto.core.daemon.AskReply
import io.thernal.otto.core.daemon.ChatReplyTo
import io.thernal.otto.core.daemon.Daemon
import java.io.File
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.channels.Channels
import java.nio.channels.ServerSocketChannel
import java.nio.file.Files
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class AnswerTest {
    /** A daemon that answers `answer` and `tell` with done and closes. */
    private fun daemon(): Pair<File, MutableList<String>> {
        val dir = Files.createTempDirectory("otto").toFile()
        val socket = dir.resolve("d.sock")
        val requests = mutableListOf<String>()
        val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX).apply { bind(UnixDomainSocketAddress.of(socket.toPath())) }
        thread(isDaemon = true) {
            while (true) {
                val client = server.accept()
                val line = Channels.newReader(client, Charsets.UTF_8).buffered().readLine() ?: continue
                synchronized(requests) { requests += line }
                val writer = Channels.newWriter(client, Charsets.UTF_8)
                val replies = when {
                    else -> listOf("""{"reply":"done","message":"ok"}""")
                }
                replies.forEach { writer.write(it + "\n") }
                writer.flush()
                client.close()
            }
        }
        return socket to requests
    }

    @Test
    fun `answer and tell carry the ask, the option and the task`() = runBlocking {
        val (socket, requests) = daemon()
        val daemon = Daemon(socket)
        daemon.answer("a1", AskReply.Option("allow"))
        daemon.answer("a3", AskReply.Answers(listOf("Yes")))
        daemon.tell("Yes", taskId = "t1")
        val sent = synchronized(requests) { requests.toList() }
        assertTrue("""{"op":"answer","askId":"a1","answer":{"optionId":"allow"}}""" in sent)
        assertTrue("""{"op":"answer","askId":"a3","answer":{"answers":["Yes"]}}""" in sent)
        assertTrue("""{"op":"tell","text":"Yes","taskId":"t1","source":"desktop"}""" in sent)
    }

    @Test
    fun `tell carries the reply when there is one and leaves it out otherwise`() = runBlocking {
        val (socket, requests) = daemon()
        val daemon = Daemon(socket)
        daemon.tell("Bunu da", taskId = "t1", replyTo = ChatReplyTo("1793100900000-0000", "Which screens?", "otto", "t1"))
        daemon.tell("Bir də", replyTo = ChatReplyTo("2-0000", "Hi", "owner"))
        daemon.tell("Plain", taskId = "t1")
        val sent = synchronized(requests) { requests.toList() }
        assertTrue(
            """{"op":"tell","text":"Bunu da","taskId":"t1","source":"desktop","replyTo":{"messageId":"1793100900000-0000","text":"Which screens?","author":"otto","taskId":"t1"}}""" in sent,
        )
        assertTrue("""{"op":"tell","text":"Bir də","source":"desktop","replyTo":{"messageId":"2-0000","text":"Hi","author":"owner"}}""" in sent)
        assertTrue("""{"op":"tell","text":"Plain","taskId":"t1","source":"desktop"}""" in sent)
    }
}
