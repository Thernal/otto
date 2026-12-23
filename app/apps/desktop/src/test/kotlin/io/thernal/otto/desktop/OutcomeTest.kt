package io.thernal.otto.desktop

import io.thernal.otto.core.daemon.AskReply
import io.thernal.otto.core.daemon.Daemon
import io.thernal.otto.desktop.board.BoardModel
import java.io.File
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.channels.Channels
import java.nio.channels.ServerSocketChannel
import java.nio.file.Files
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking

class OutcomeTest {
    /** A daemon that answers every request with [reply], after [delayMs]. */
    private fun daemon(reply: String, delayMs: Long = 0): File {
        val socket = Files.createTempDirectory("otto").toFile().resolve("d.sock")
        val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX).apply { bind(UnixDomainSocketAddress.of(socket.toPath())) }
        thread(isDaemon = true) {
            while (true) {
                val client = server.accept()
                thread(isDaemon = true) {
                    Channels.newReader(client, Charsets.UTF_8).buffered().readLine()
                    Thread.sleep(delayMs)
                    Channels.newWriter(client, Charsets.UTF_8).apply { write(reply + "\n"); flush() }
                    client.close()
                }
            }
        }
        return socket
    }

    private val refused = """{"reply":"error","message":"no Otto here"}"""

    @Test
    fun `an answer to an ask returns how it ended`() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default)
        assertEquals(Outcome.Done, BoardModel(scope, Daemon(daemon("""{"reply":"done","message":"ok"}"""))).answer("a1", AskReply.Option("allow")))
        assertEquals(Outcome.Failed("no Otto here"), BoardModel(scope, Daemon(daemon(refused))).answer("a1", AskReply.Option("allow")))
        scope.cancel()
    }
}
