package io.thernal.otto.core.daemon

import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.SocketChannel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** The way to the daemon: its Unix socket, or on Windows the loopback link into WSL2. Both speak the same protocol. */
sealed interface DaemonEndpoint {
    /** A new connection, ready for its request. Fails with a [DaemonException] where no daemon is set up. */
    fun open(): SocketChannel

    /** `daemon.sock`: a Mac's and a Linux's. */
    data class Unix(val socket: File) : DaemonEndpoint {
        override fun open(): SocketChannel {
            if (!socket.exists()) {
                throw DaemonException("the Otto daemon is not running on this computer (`otto install`)")
            }
            return SocketChannel.open(StandardProtocolFamily.UNIX).apply {
                connect(UnixDomainSocketAddress.of(socket.toPath()))
            }
        }
    }

    /**
     * `127.0.0.1` on the port [file] (`link.json`, `{ "port", "token" }`) names, its token sent as the first line.
     * The file is read at every connection; the token never leaves this class but over that connection.
     */
    class Link(private val file: () -> File) : DaemonEndpoint {
        override fun open(): SocketChannel {
            val kept = file().takeIf(File::isFile)
                ?: throw DaemonException(
                    "the Otto daemon is not running in WSL2 on this computer (`otto install` there)",
                )
            // A parser's message would quote the file, the token with it.
            val (port, token) = runCatching {
                val fields = Json.parseToJsonElement(kept.readText()).jsonObject
                fields.getValue("port").jsonPrimitive.int to fields.getValue("token").jsonPrimitive.content
            }.getOrNull() ?: throw DaemonException("the daemon's link file cannot be read")
            val channel = SocketChannel.open(InetSocketAddress(InetAddress.getByName(LOOPBACK), port))
            val first = buildJsonObject { put(key = "token", value = token) }.toString() + "\n"
            val bytes = ByteBuffer.wrap(first.toByteArray())
            while (bytes.hasRemaining()) {
                channel.write(bytes)
            }
            return channel
        }
    }

    companion object {
        /**
         * The endpoint of [os]: the link on Windows, else the socket `OTTO_SOCKET` names ([socketOverride], as the
         * daemon reads it) or the `daemon.sock` in the folder of this [instance].
         */
        fun of(
            os: HostOs = HostOs.current,
            files: DaemonFiles = DaemonFiles.current,
            socketOverride: String? = System.getenv("OTTO_SOCKET"),
            instance: OttoInstance = OttoInstance.current,
        ): DaemonEndpoint = if (os == HostOs.Windows) {
            Link { files.file("~/${instance.configFolder}/link.json") }
        } else {
            Unix(
                socketOverride?.takeIf(
                    String::isNotBlank,
                )?.let(::File) ?: files.file("~/${instance.configFolder}/daemon.sock"),
            )
        }
    }
}

private const val LOOPBACK = "127.0.0.1"
