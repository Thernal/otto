package io.thernal.otto.desktop

import io.thernal.otto.core.daemon.AskReply
import io.thernal.otto.core.daemon.Daemon
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.desktop.board.BoardModel
import io.thernal.otto.desktop.desk.DeskOtto
import io.thernal.otto.desktop.desk.DeskRetry
import java.io.File
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.channels.Channels
import java.nio.channels.ServerSocketChannel
import java.nio.file.Files
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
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
    fun `a refused message is a failure with a retryable notice`() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default)
        val model = OttoModel(scope, Daemon(daemon(refused)))
        val outcome = model.send("Hello")
        assertEquals(Outcome.Failed("no Otto here"), outcome)
        val notice = model.state.value.notice
        assertEquals("Not sent — no Otto here", notice?.text)
        assertEquals(DeskRetry.Send, notice?.retry)
        assertTrue(!model.state.value.sending)
        scope.cancel()
    }

    @Test
    fun `a taken message is done and leaves no notice`() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default)
        val model = OttoModel(scope, Daemon(daemon("""{"reply":"done","message":"sent"}""")))
        assertEquals(Outcome.Done, model.send("Hello"))
        assertNull(model.state.value.notice)
        scope.cancel()
    }

    @Test
    fun `a second send while one is on its way is refused in the result and in a notice`() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default)
        val model = OttoModel(scope, Daemon(daemon("""{"reply":"done","message":"sent"}""", delayMs = 400)))
        val first = scope.launch { model.send("one") }
        while (!model.state.value.sending) {
            Thread.sleep(5)
        }
        val second = model.send("two")
        assertTrue(second is Outcome.Failed)
        assertTrue(model.state.value.notice?.text.orEmpty().startsWith("Not sent"))
        first.join()
        scope.cancel()
    }

    @Test
    fun `stop says it stopped, or why it could not`() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default)
        val done = OttoModel(scope, Daemon(daemon("""{"reply":"done","message":"interrupted"}""")))
        assertEquals(Outcome.Done, done.act("interrupt"))
        assertEquals("Stopped Otto's turn", done.state.value.notice?.text)
        val failed = OttoModel(scope, Daemon(daemon(refused)))
        assertTrue(failed.act("interrupt") is Outcome.Failed)
        assertEquals(DeskRetry.Stop, failed.state.value.notice?.retry)
        assertTrue(failed.state.value.notice?.isError == true)
        scope.cancel()
    }

    @Test
    fun `an answer to an ask returns how it ended`() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default)
        assertEquals(Outcome.Done, BoardModel(scope, Daemon(daemon("""{"reply":"done","message":"ok"}"""))).answer("a1", AskReply.Option("allow")))
        assertEquals(Outcome.Failed("no Otto here"), BoardModel(scope, Daemon(daemon(refused))).answer("a1", AskReply.Option("allow")))
        scope.cancel()
    }

    @Test
    fun `stop is off with the reason for each state Otto cannot be stopped in`() {
        fun otto(state: DsState, canStop: Boolean = false) = DeskOtto(state, "", canStop, "", "")
        assertNull(otto(DsState.Working, canStop = true).stopReason)
        assertEquals("Nothing to stop — Otto is idle", otto(DsState.Idle).stopReason)
        assertEquals("Nothing to stop — Otto is waiting for you", otto(DsState.Needs).stopReason)
        assertEquals("Can't stop — the computer is offline", otto(DsState.Offline).stopReason)
    }
}
