package io.thernal.otto.desktop.remote

import io.thernal.otto.core.daemon.AskReply
import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.core.daemon.ItemKey
import io.thernal.otto.core.daemon.LinkEvent
import io.thernal.otto.core.daemon.Src
import io.thernal.otto.core.protocol.CommandDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.core.protocol.toCanonicalJson
import io.thernal.otto.desktop.Outcome
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class RemoteTest {
    private val firebase = FakeFirebase()
    private val folder: File = Files.createTempDirectory("otto-remote").toFile()

    @AfterTest
    fun tearDown() {
        firebase.stop()
    }

    private suspend fun signedIn(): FirebaseSession = FirebaseSession(firebase.config, folder).also { it.signIn("google-id") }

    private fun client(session: FirebaseSession) = RtdbClient(firebase.url, session::token)

    private fun desk(session: FirebaseSession, browser: (String) -> Unit = {}) = RemoteDesk(
        folder = folder,
        google = GoogleSignIn(firebase.config, browser),
        session = session,
        client = client(session),
        checkMs = 50,
    )

    private fun <T> run(block: suspend CoroutineScope.() -> T): T = runBlocking { withTimeout(20_000) { block() } }

    private val mac = """{"name":"Quiet Heron","named":"default","platform":"linux","startedAt":1,"lastSeenAt":900,"aliases":{}}"""
    private val session = """{"accountId":"a","alias":"work","project":"p","cwd":"~","state":"working","updatedAt":2}"""

    // ── the key and the QR ──────────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `a signature verifies with the public key, and the key survives a restart`() {
        val key = DeviceKey(folder)
        val signature = key.sign("text".toByteArray())
        fun verify(publicKey: String) = Signature.getInstance("SHA256withECDSA").run {
            initVerify(KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(publicKey))))
            update("text".toByteArray())
            verify(Base64.getDecoder().decode(signature))
        }
        assertTrue(verify(key.publicKey()))
        val again = DeviceKey(folder)
        assertEquals(key.publicKey(), again.publicKey())
        assertTrue(verify(again.publicKey()))
        assertNotEquals(key.publicKey(), DeviceKey(Files.createTempDirectory("other").toFile()).publicKey())
    }

    @Test
    fun `the add link carries the fields the phone's parser reads`() {
        val key = DeviceKey(folder).publicKey()
        val link = addLink("dev1234567890abc", key, "Quiet Heron & co", 1_800_000_000_000)
        assertTrue(link.startsWith("otto://add?device=dev1234567890abc&key="))
        val fields = link.substringAfter('?').split('&').associate { it.substringBefore('=') to java.net.URLDecoder.decode(it.substringAfter('='), Charsets.UTF_8).let { v -> v } }
        assertEquals("desktop", fields["platform"])
        assertEquals("1800000000000", fields["exp"])
        // The base64 key keeps its plus signs: only %XX is decoded on the phone.
        assertEquals(key, link.substringAfter("&key=").substringBefore('&').replace("%3D", "="))
        assertContains(link, "name=Quiet%20Heron%20%26%20co")
    }

    // ── the sign-in ────────────────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `Google's page hands a code to the loopback and Firebase trades it for a session that is kept`() = run {
        val google = GoogleSignIn(firebase.config) { page ->
            val query = URI(page).rawQuery.split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
            val redirect = java.net.URLDecoder.decode(query.getValue("redirect_uri"), Charsets.UTF_8)
            CoroutineScope(Dispatchers.IO).async { java.net.URI("$redirect/?code=abc&state=${query.getValue("state")}").toURL().readText() }
        }
        val idToken = google.signIn()
        assertEquals("google-id", idToken)
        val session = FirebaseSession(firebase.config, folder)
        session.signIn(idToken)
        assertEquals("id-1", session.token())
        assertContains(firebase.requests.single { it.startsWith("POST /v1/accounts:signInWithIdp") }, "providerId=google.com")
        // A new run of the app is still signed in, and a token comes from the refresh token alone.
        val restarted = FirebaseSession(firebase.config, folder)
        assertTrue(restarted.isSignedIn.value)
        assertEquals("id-1", restarted.token())
        assertTrue(firebase.requests.any { it.startsWith("POST /v1/token") && "refresh_token=refresh-1" in it })
    }

    @Test
    fun `a forged redirect is refused and nothing is signed in`() = run {
        val google = GoogleSignIn(firebase.config) { page ->
            val query = URI(page).rawQuery.split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
            val redirect = java.net.URLDecoder.decode(query.getValue("redirect_uri"), Charsets.UTF_8)
            CoroutineScope(Dispatchers.IO).async { runCatching { java.net.URI("$redirect/?code=abc&state=wrong").toURL().readText() } }
        }
        val problem = runCatching { google.signIn() }.exceptionOrNull()
        assertTrue(problem != null)
        assertTrue(firebase.requests.none { it.contains("google/token") })
    }

    // ── the stream ─────────────────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `the database becomes hello, one snapshot and then a change per item, all remote`() = run {
        firebase.set("macs/m2", mac)
        firebase.set("live/m2/s1", session)
        firebase.set("asks/k1", """{"macId":"m2","kind":"permission"}""")
        val events = mutableListOf<LinkEvent>()
        val scope = CoroutineScope(Dispatchers.IO)
        RemoteLink(client(signedIn()), "Desk", retryMs = 50, pingMs = 10_000).events().onEach { events += it }.launchIn(scope)
        waitFor { events.any { it is LinkEvent.Snapshot } }
        val hello = events.first() as LinkEvent.Hello
        assertEquals(2, hello.link)
        val snapshot = events.filterIsInstance<LinkEvent.Snapshot>().single()
        assertEquals(
            setOf(ItemKey("macs", "m2", "m2"), ItemKey("live", "m2", "s1"), ItemKey("asks", "m2", "k1")),
            snapshot.items.map { it.id }.toSet(),
        )
        assertTrue(snapshot.items.all { it.src == Src.Remote })
        // A change: one item only; a removal: its value is gone.
        firebase.set("live/m2/s1/state", "\"idle\"")
        waitFor { events.any { it is LinkEvent.Change } }
        val change = events.filterIsInstance<LinkEvent.Change>().single()
        assertEquals(ItemKey("live", "m2", "s1"), change.item.id)
        assertEquals("idle", change.item.value!!.jsonObject.getValue("state").jsonPrimitive.content)
        assertEquals(snapshot.rev + 1, change.rev)
        firebase.set("asks/k1", null)
        waitFor { events.filterIsInstance<LinkEvent.Change>().size == 2 }
        assertNull(events.filterIsInstance<LinkEvent.Change>().last().item.value)
        scope.cancel()
    }

    @Test
    fun `a stream the rules refuse ends the link with its failure`() = run {
        firebase.isDenied = true
        val failure = runCatching { RemoteLink(client(signedIn()), "Desk", retryMs = 50).events().first { it is LinkEvent.Snapshot } }.exceptionOrNull()
        assertIs<HttpFailure>(failure)
        assertEquals(401, failure.status)
    }

    // ── the desktop as a device ────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun `signed in but not added, it shows the QR and reads nothing until a phone adds it`() = run {
        val desk = desk(signedIn())
        val events = mutableListOf<LinkEvent>()
        val scope = CoroutineScope(Dispatchers.IO)
        desk.events().onEach { events += it }.launchIn(scope)
        waitFor { desk.status.value is io.thernal.otto.desktop.remote.RemoteStatus.NeedsAdding }
        val waiting = desk.status.value as RemoteStatus.NeedsAdding
        assertContains(waiting.link, "device=${desk.deviceId}")
        assertContains(waiting.link, "platform=desktop")
        assertTrue(events.isEmpty())
        assertEquals(0, firebase.openStreams)
        // The phone adds it (the daemon writes the device, with no push token).
        firebase.set("devices/${desk.deviceId}", """{"name":"Desk","platform":"desktop","publicKey":"k","pairedAt":1,"lastSeenAt":1}""")
        waitFor { events.any { it is LinkEvent.Snapshot } }
        assertEquals(RemoteStatus.Active, desk.status.value)
        scope.cancel()
    }

    @Test
    fun `a command is signed as the phone signs it and its result comes back`() = run {
        val desk = desk(signedIn())
        firebase.set("macs/m2", mac)
        val result = async(Dispatchers.IO) { desk.command("m2", "continue", mapOf("sessionId" to "s1")) }
        val command = waitForValue {
            (firebase.get("commands/m2") as? JsonObject)?.values?.firstOrNull()
        }
        val id = (firebase.get("commands/m2") as JsonObject).keys.single()
        val dto = ProtocolJson.decodeFromJsonElement(CommandDto.serializer(), command)
        assertEquals("m2", dto.macId)
        assertEquals(desk.deviceId, dto.deviceId)
        assertTrue(dto.expiresAt - dto.issuedAt <= 5 * 60_000)
        val signed = JsonObject((ProtocolJson.encodeToJsonElement(CommandDto.serializer(), dto) as JsonObject) - "signature").toCanonicalJson()
        val verifies = Signature.getInstance("SHA256withECDSA").run {
            initVerify(KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(DeviceKey(folder).publicKey()))))
            update(signed.toByteArray())
            verify(Base64.getDecoder().decode(dto.signature))
        }
        assertTrue(verifies)
        firebase.set("results/$id", """{"state":"done","output":"ok","updatedAt":5}""")
        assertEquals(CommandResult.Done("ok"), result.await())
        // The result is deleted once read, as the phone does.
        waitFor { firebase.get("results/$id") == null }
    }

    @Test
    fun `an answer is a signed command to the computer that asks`() = run {
        val desk = desk(signedIn())
        firebase.set("macs/m2", mac)
        assertEquals(Outcome.Failed("The ask is closed"), desk.answer("k1", AskReply.Option("allow")))
        firebase.set("asks/k1", """{"macId":"m2","kind":"permission"}""")
        val result = async(Dispatchers.IO) { desk.answer("k1", AskReply.Option("allow")) }
        val command = waitForValue {
            (firebase.get("commands/m2") as? JsonObject)?.values?.firstOrNull()
        }
        val id = (firebase.get("commands/m2") as JsonObject).keys.single()
        val dto = ProtocolJson.decodeFromJsonElement(CommandDto.serializer(), command)
        assertEquals("askAnswer", dto.name)
        assertEquals(mapOf("askId" to "k1", "optionId" to "allow"), dto.args.mapValues { (_, value) -> value.jsonPrimitive.content })
        assertEquals(null, firebase.get("asks/k1/answer"))
        firebase.set("results/$id", """{"state":"done","updatedAt":5}""")
        assertEquals(Outcome.Done, result.await())
    }

    @Test
    fun `the node tree applies puts and patches and drops what is emptied`() {
        var root: kotlinx.serialization.json.JsonElement? = null
        root = root.setAt(listOf("a", "b"), kotlinx.serialization.json.JsonPrimitive(1))
        root = root.setAt(listOf("a", "c"), kotlinx.serialization.json.JsonPrimitive(2))
        assertEquals("""{"a":{"b":1,"c":2}}""", root.toString())
        root = root.setAt(listOf("a", "b"), null).setAt(listOf("a", "c"), null)
        assertNull(root)
        assertFalse(firebase.openStreams > 0)
    }

    private suspend fun waitFor(condition: () -> Boolean) {
        withTimeout(10_000) { while (!condition()) delay(20) }
    }

    private suspend fun <T : Any> waitForValue(read: () -> T?): T {
        var value: T? = null
        waitFor { read().also { value = it } != null }
        return value!!
    }
}
