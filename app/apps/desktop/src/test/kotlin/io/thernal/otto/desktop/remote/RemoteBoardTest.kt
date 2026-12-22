package io.thernal.otto.desktop.remote

import io.thernal.otto.core.daemon.AskReply
import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.core.daemon.Daemon
import io.thernal.otto.desktop.Outcome
import io.thernal.otto.desktop.FakeDaemon
import io.thernal.otto.desktop.board.BoardModel
import io.thernal.otto.desktop.board.BoardSource
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class RemoteBoardTest {
    private val firebase = FakeFirebase()
    private val folder = Files.createTempDirectory("otto-remote-board").toFile()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val socket = Files.createTempDirectory("otto-sock").toFile().resolve("d.sock")

    @AfterTest
    fun tearDown() {
        scope.cancel()
        firebase.stop()
    }

    private fun live(project: String, state: String) =
        """{"accountId":"a","alias":"work","project":"$project","cwd":"~","state":"$state","updatedAt":2}"""

    private val mac = """{"name":"Quiet Heron","platform":"linux","startedAt":1,"lastSeenAt":900,"aliases":{}}"""

    private suspend fun waitFor(condition: () -> Boolean) {
        withTimeout(20_000) { while (!condition()) delay(20) }
    }

    @Test
    fun `with no daemon an added desktop reads the database, and a daemon arriving takes over with no double row`() = runBlocking {
        val session = FirebaseSession(firebase.config, folder).also { it.signIn("google-id") }
        val desk = RemoteDesk(folder, GoogleSignIn(firebase.config) {}, session, RtdbClient(firebase.url, session::token), checkMs = 50)
        firebase.set("devices/${desk.deviceId}", """{"name":"Desk","platform":"desktop","publicKey":"k","pairedAt":1,"lastSeenAt":1}""")
        firebase.set("macs/m1", mac)
        firebase.set("macs/m2", mac)
        firebase.set("live/m1/s9", live("old-echo", "idle"))
        firebase.set("live/m2/s1", live("elsewhere", "working"))
        val board = BoardModel(scope, daemon = Daemon(socket), macId = { null }, remote = desk).also(BoardModel::start)

        waitFor { board.state.value.board.live["m2"]?.containsKey("s1") == true }
        assertEquals(BoardSource.Remote, board.state.value.source)
        assertEquals(false, board.state.value.isDaemonHere)
        assertEquals(setOf("m1", "m2"), board.state.value.board.live.keys)

        // The daemon of computer m1 starts: its snapshot has its own session (local) and m2's from its mirror (remote).
        val hello = """{"reply":"hello","link":2,"run":"r1","macId":"m1","name":"Quiet Heron"}"""
        val snapshot = """{"reply":"snapshot","rev":1,"items":[""" +
            """{"topic":"live","macId":"m1","key":"s9","value":${live("local", "working")},"src":"local","at":5},""" +
            """{"topic":"live","macId":"m2","key":"s1","value":${live("elsewhere", "working")},"src":"remote","at":5}]}"""
        FakeDaemon(socket) { listOf(hello, snapshot) }
        waitFor { board.state.value.board.live["m1"]?.get("s9")?.project == "local" }
        assertEquals(1, board.state.value.board.live.getValue("m1").size)
        assertEquals(1, board.state.value.board.live.getValue("m2").size)
        assertTrue(board.state.value.isDaemonHere)
    }

    @Test
    fun `reading remotely, each computer's load is on the board`() = runBlocking {
        val session = FirebaseSession(firebase.config, folder).also { it.signIn("google-id") }
        val desk = RemoteDesk(folder, GoogleSignIn(firebase.config) {}, session, RtdbClient(firebase.url, session::token), checkMs = 50)
        firebase.set("devices/${desk.deviceId}", """{"name":"Desk","platform":"desktop","publicKey":"k","pairedAt":1,"lastSeenAt":1}""")
        firebase.set("load/m2", """{"budget":8,"used":3,"at":5}""")
        val board = BoardModel(scope, daemon = Daemon(socket), macId = { null }, remote = desk).also(BoardModel::start)

        waitFor { board.state.value.board.loads["m2"]?.used == 3 }
    }

    @Test
    fun `reading remotely, an answer and a command go to the database signed in the desktop's name`() = runBlocking {
        val session = FirebaseSession(firebase.config, folder).also { it.signIn("google-id") }
        val desk = RemoteDesk(folder, GoogleSignIn(firebase.config) {}, session, RtdbClient(firebase.url, session::token), checkMs = 50)
        firebase.set("devices/${desk.deviceId}", """{"name":"Desk","platform":"desktop","publicKey":"k","pairedAt":1,"lastSeenAt":1}""")
        firebase.set("macs/m2", mac)
        val board = BoardModel(scope, daemon = Daemon(socket), macId = { null }, remote = desk).also(BoardModel::start)
        waitFor { board.state.value.source == BoardSource.Remote && board.state.value.board.macs.isNotEmpty() }

        firebase.set("asks/k1", """{"macId":"m3","kind":"text"}""")
        val answered = scope.async { board.answer("k1", AskReply.Text("go on")) }
        waitFor { firebase.get("commands/m3") != null }
        val (answerId, answer) = (firebase.get("commands/m3") as JsonObject).entries.single()
        assertEquals("go on", (answer as JsonObject).getValue("args").jsonObject.getValue("text").jsonPrimitive.content)
        firebase.set("results/$answerId", """{"state":"done","updatedAt":5}""")
        assertEquals(Outcome.Done, answered.await())

        val result = scope.async { board.command("continue", mapOf("sessionId" to "s1")) }
        waitFor { firebase.get("commands/m2") != null }
        val id = (firebase.get("commands/m2") as JsonObject).keys.single()
        firebase.set("results/$id", """{"state":"failed","error":"no such session","updatedAt":5}""")
        assertEquals(CommandResult.Failed("no such session"), result.await())
        assertEquals(CommandResult.Failed("A card is run from your phone"), board.command("runAction", mapOf("actionId" to "a1")))
    }
}
