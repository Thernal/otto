package io.thernal.otto.desktop

import io.thernal.otto.core.daemon.Daemon
import java.io.File
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.channels.Channels
import java.nio.channels.ServerSocketChannel
import java.nio.file.Files
import kotlin.concurrent.thread

/** A daemon on a temporary Unix socket: [requests] are the lines it was sent, each answered with [answer]'s lines. */
class FakeDaemon(
    val socket: File = Files.createTempDirectory("otto").toFile().resolve("d.sock"),
    private val answer: (String) -> List<String>,
) {
    val requests: MutableList<String> = mutableListOf()

    init {
        val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX).apply { bind(UnixDomainSocketAddress.of(socket.toPath())) }
        thread(isDaemon = true) {
            while (true) {
                val client = server.accept()
                val line = Channels.newReader(client, Charsets.UTF_8).buffered().readLine()
                if (line != null) {
                    synchronized(requests) { requests += line }
                    Channels.newWriter(client, Charsets.UTF_8).apply {
                        answer(line).forEach { write(it + "\n") }
                        flush()
                    }
                }
                client.close()
            }
        }
    }

    fun daemon(): Daemon = Daemon(socket)

    fun sent(): List<String> = synchronized(requests) { requests.toList() }
}
