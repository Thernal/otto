package io.thernal.otto.desktop

import io.thernal.otto.core.daemon.ChatRole
import io.thernal.otto.core.daemon.Daemon
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.channels.Channels
import java.nio.channels.ServerSocketChannel
import java.nio.file.Files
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

class SocketTest {
    /** A daemon on a Mac Otto does not run on: `chat` refused, `tell` relayed, `status` answered. */
    private fun elsewhereDaemon(): Pair<java.io.File, MutableList<String>> {
        val dir = Files.createTempDirectory("otto").toFile()
        val socket = dir.resolve("d.sock")
        val requests = mutableListOf<String>()
        val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX).apply { bind(UnixDomainSocketAddress.of(socket.toPath())) }
        thread(isDaemon = true) {
            while (true) {
                val client = server.accept()
                val line = Channels.newReader(client, Charsets.UTF_8).buffered().readLine() ?: continue
                synchronized(requests) { requests += line }
                val reply = when {
                    "\"chat\"" in line -> """{"reply":"error","message":"Otto does not run on this Mac; `otto send` reaches it"}"""
                    "\"tell\"" in line -> """{"reply":"done","message":"relayed to Otto on MacBook Pro"}"""
                    else -> """{"reply":"done","message":"Otto runs on MacBook Pro"}"""
                }
                Channels.newWriter(client, Charsets.UTF_8).apply { write(reply + "\n"); flush() }
                client.close()
            }
        }
        return socket to requests
    }

    @Test
    fun `on another Mac the owner's words are relayed and Otto's reports are shown`() = runBlocking {
        val (socket, requests) = elsewhereDaemon()
        val inbox = Files.createTempDirectory("inbox").toFile().apply { resolve("20261117-1000.md").writeText("Regress test: 5 of 6 pass.") }
        val scope = CoroutineScope(Dispatchers.Default)
        val model = OttoModel(scope, Daemon(socket), Reports(inbox))
        model.start()
        withTimeout(10_000) { model.state.first { it.place == Place.Elsewhere && it.rows.isNotEmpty() } }
        model.send("Test this build")
        val state = withTimeout(10_000) { model.state.first { s -> s.rows.any { it.role == ChatRole.Owner } } }
        assertEquals(listOf("Regress test: 5 of 6 pass.", "Test this build"), state.rows.map(Row::text))
        assertTrue(synchronized(requests) { requests.any { "\"op\":\"tell\"" in it && "\"source\":\"desktop\"" in it } })
        scope.cancel()
    }

    @Test
    fun `on Otto's Mac a message reaches the running Otto`() = runBlocking {
        if (System.getenv("OTTO_LIVE") != "1") return@runBlocking
        val daemon = Daemon()
        assertTrue(daemon.assistant("status").startsWith("Otto on this Mac"))
        val answer = daemon.tell("Sınaq masaüstündən: yalnız 'masaüstü işləyir' deyə bir sətirlə cavab ver.")
        assertTrue(answer.startsWith("sent to Otto"), answer)
        val entry = withTimeout(120_000) { daemon.chat().first { it.role == ChatRole.Assistant && "masaüstü" in it.text.lowercase() } }
        println("Otto: ${entry.text}")
    }
}
