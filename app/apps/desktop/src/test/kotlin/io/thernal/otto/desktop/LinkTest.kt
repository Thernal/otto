package io.thernal.otto.desktop

import io.thernal.otto.core.daemon.Daemon
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.desktop.board.BoardModel
import io.thernal.otto.desktop.board.BoardState
import io.thernal.otto.desktop.desk.toDesk
import java.io.File
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.channels.Channels
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.TimeZone

class LinkTest {
    /** A fake daemon: each `subscribe` connection gets the lines [serve] writes for its request; no network anywhere. */
    private class Fake(val serve: (request: String, write: (String) -> Unit, connection: Int) -> Unit) {
        val socket: File = Files.createTempDirectory("otto").toFile().resolve("d.sock")
        val requests = LinkedBlockingQueue<String>()
        private val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX)
            .apply { bind(UnixDomainSocketAddress.of(socket.toPath())) }

        init {
            thread(isDaemon = true) {
                var connection = 0
                while (true) {
                    val client = server.accept()
                    val index = connection++
                    thread(isDaemon = true) { handle(client, index) }
                }
            }
        }

        private fun handle(client: SocketChannel, index: Int) {
            val request = Channels.newReader(client, Charsets.UTF_8).buffered().readLine() ?: return
            requests += request
            val writer = Channels.newWriter(client, Charsets.UTF_8)
            serve(request, { line -> writer.write(line + "\n"); writer.flush() }, index)
            client.close()
        }
    }

    private val live = """{"accountId":"a","alias":"work","project":"p","cwd":"~","state":"idle","updatedAt":1}"""
    private fun assistant(state: String) = """{"macId":"m1","mac":"home-mac","alias":"work","state":"$state","updatedAt":3}"""
    private val mac = """{"name":"home-mac","aliases":{},"startedAt":1,"lastSeenAt":${System.currentTimeMillis()}}"""

    private fun snapshot(run: String, rev: Int, vararg sessions: String): List<String> = listOf(
        """{"reply":"hello","link":2,"run":"$run","macId":"m1","name":"home-mac"}""",
        """{"reply":"snapshot","rev":$rev,"items":[""" +
            """{"topic":"macs","macId":"m1","key":"m1","value":$mac,"src":"local","at":1},""" +
            """{"topic":"assistant","macId":"m1","key":"assistant","value":${assistant("idle")},"src":"local","at":1}""" +
            sessions.joinToString("") { """,{"topic":"live","macId":"m1","key":"$it","value":$live,"src":"local","at":1}""" } +
            "]}",
    )

    @Test
    fun `subscribe yields hello, snapshot, change and ping, and asks with since after a break`() = runBlocking {
        val fake = Fake { _, write, _ ->
            snapshot("r1", 1, "s1").forEach(write)
            write("""{"reply":"change","rev":2,"topic":"live","macId":"m1","key":"s1","value":null,"src":"local","at":2}""")
            write("""{"reply":"ping","rev":2}""")
            write("""{"reply":"future","x":1}""")
        }
        val events = withTimeout(10_000) { Daemon(fake.socket).subscribe(io.thernal.otto.core.daemon.Since("r0", 7)).toList() }
        assertEquals(
            listOf("Hello", "Snapshot", "Change", "Ping"),
            events.map { it::class.simpleName },
        )
        assertEquals("""{"op":"subscribe","since":{"run":"r0","rev":7}}""", fake.requests.take())
    }

    @Test
    fun `a worker's change shows on the desktop in under a second, with no network`() = runBlocking {
        val gate = LinkedBlockingQueue<Unit>()
        val fake = Fake { _, write, _ ->
            snapshot("r1", 1).forEach(write)
            gate.take()
            write("""{"reply":"change","rev":2,"topic":"assistant","macId":"m1","key":"assistant","value":${assistant("working")},"src":"local","at":2}""")
            Thread.sleep(60_000)
        }
        val scope = CoroutineScope(Dispatchers.Default)
        val model = BoardModel(scope, Daemon(fake.socket))
        model.start()
        withTimeout(10_000) { model.state.first { it.isConnected && it.board.macs.isNotEmpty() } }
        val zone = TimeZone.UTC
        val before = model.state.value.toDesk(Instant.fromEpochMilliseconds(System.currentTimeMillis()), zone)
        assertFalse(before.isOttoTyping)
        val sent = System.nanoTime()
        gate.put(Unit)
        val row = withTimeout(1_000) {
            model.state.first { it.board.assistants.values.any { otto -> otto.state.name == "Working" } }
                .toDesk(Instant.fromEpochMilliseconds(System.currentTimeMillis()), zone)
        }
        val tookMs = (System.nanoTime() - sent) / 1_000_000
        assertTrue(tookMs < 1_000, "took $tookMs ms")
        assertEquals(DsState.Working, row.otto.state)
        scope.cancel()
    }

    @Test
    fun `a daemon restart leaves no stale rows and no empty list in between`() = runBlocking {
        val fake = Fake { _, write, connection ->
            if (connection == 0) {
                snapshot("r1", 4, "old").forEach(write)
                Thread.sleep(300)
                // The connection closes with the daemon.
            } else {
                snapshot("r2", 1, "new").forEach(write)
                Thread.sleep(60_000)
            }
        }
        val scope = CoroutineScope(Dispatchers.Default)
        val model = BoardModel(scope, Daemon(fake.socket))
        val seen = mutableListOf<BoardState>()
        val watcher = scope.launch { model.state.collect { synchronized(seen) { seen += it } } }
        model.start()
        val settled = withTimeout(15_000) { model.state.first { it.isConnected && it.board.live["m1"]?.keys == setOf("new") } }
        assertEquals(setOf("new"), settled.board.live.getValue("m1").keys)
        watcher.cancel()
        val states = synchronized(seen) { seen.toList() }
        assertTrue(states.any { !it.isConnected && it.board.live["m1"]?.keys == setOf("old") }, "the old rows stay, marked not here")
        val populated = states.dropWhile { it.board.live.isEmpty() }
        assertTrue(populated.none { it.board.live.isEmpty() }, "the list never goes empty between the runs")
        assertEquals("""{"op":"subscribe","since":{"run":"r1","rev":4}}""", fake.requests.take().let { fake.requests.take() })
        scope.cancel()
    }

    @Test
    fun `no ping for the silence window is not here, a line brings it back`() = runBlocking {
        val gate = LinkedBlockingQueue<Unit>()
        val fake = Fake { _, write, _ ->
            snapshot("r1", 1).forEach(write)
            gate.take()
            write("""{"reply":"ping","rev":1}""")
            Thread.sleep(60_000)
        }
        val scope = CoroutineScope(Dispatchers.Default)
        val model = BoardModel(scope, Daemon(fake.socket), silenceMs = 1_500)
        model.start()
        withTimeout(10_000) { model.state.first { it.isConnected } }
        val lost = withTimeout(10_000) { model.state.first { !it.isConnected && it.lostAt != null } }
        assertTrue(lost.board.macs.isNotEmpty(), "what it showed stays")
        gate.put(Unit)
        withTimeout(10_000) { model.state.first { it.isConnected && it.lostAt == null } }
        scope.cancel()
    }

    @Test
    fun `the desktop app no longer calls watch`() {
        val source = File("src/main").walkTopDown().filter { it.extension == "kt" }
            .filter { "watch()" in it.readText() }.toList()
        assertTrue(source.isEmpty(), source.toString())
    }
}
