package io.thernal.otto.features.otto.impl.data.repository

import io.thernal.otto.features.otto.api.domain.model.OttoSharedLocal
import io.thernal.otto.core.firebase.database.testing.FakeRealtimeDatabase
import io.thernal.otto.core.storage.testing.FakeKeyValueStore
import io.thernal.otto.features.auth.api.domain.model.MacPin
import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.otto.impl.data.source.FakeOttoDao
import io.thernal.otto.features.otto.impl.data.source.OttoLocalDataSource
import io.thernal.otto.features.otto.impl.data.source.OttoRemoteDataSourceImpl
import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase
import io.thernal.otto.features.otto.impl.data.source.OttoUriReader
import okio.Buffer
import okio.ByteString.Companion.toByteString
import kotlin.io.encoding.Base64
import io.thernal.otto.features.otto.impl.domain.model.OttoDelivery
import io.thernal.otto.features.otto.impl.domain.model.OttoProfile
import io.thernal.otto.features.otto.impl.data.model.OttoMessageEntity
import io.thernal.otto.core.protocol.ChatRole
import io.thernal.otto.features.otto.impl.data.mapper.toOttoMessage
import io.thernal.otto.features.otto.impl.domain.model.OttoUpload
import io.thernal.otto.features.otto.impl.domain.model.OttoPhoto
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class OttoRepositoryImplTest {
    private val fakeDatabase = FakeRealtimeDatabase()
    private val writes = mutableListOf<String>()
    private val realtimeDatabase = object : RealtimeDatabase by fakeDatabase {
        override suspend fun set(
            path: String,
            value: JsonElement,
        ) {
            writes += path
            fakeDatabase.set(path = path, value = value)
        }
    }
    private val contents = mutableMapOf<String, ByteArray>()
    private val ottoDao = FakeOttoDao()
    private val keyValueStore = FakeKeyValueStore()
    private val ran = mutableListOf<Pair<CommandName, Map<String, String>>>()
    private var answer: (CommandName, Map<String, String>) -> CommandOutcome = { _, _ -> CommandOutcome.Unanswered }
    private val now = BASELINE
    private val clock = object : Clock {
        override fun now(): Instant {
            return Instant.fromEpochMilliseconds(now)
        }
    }
    private val ottoRepository = OttoRepositoryImpl(
        authSharedRepository = object : AuthSharedRepository {
            override suspend fun signOut() {}

            override fun pairedDeviceId(): Flow<String?> {
                return MutableStateFlow(DEVICE_ID)
            }

            override suspend fun sign(text: String): String {
                error("not signed in this test")
            }

            override fun macPins(): Flow<Map<String, MacPin>> {
                return flowOf(emptyMap())
            }
        },
        commandSharedRepository = object : CommandSharedRepository {
            override suspend fun run(
                macId: String,
                name: CommandName,
                args: Map<String, String>,
            ): CommandOutcome {
                check(macId == MAC_ID) { "sent to $macId" }
                ran += name to args
                return answer(name, args)
            }

            override suspend fun runJson(
                macId: String,
                name: CommandName,
                args: JsonObject,
            ): CommandOutcome {
                error("not run in this test")
            }
        },
        ottoRemoteDataSource = OttoRemoteDataSourceImpl(realtimeDatabase = realtimeDatabase),
        ottoLocalDataSource = OttoLocalDataSource(keyValueStore = keyValueStore),
        ottoDao = ottoDao,
        uriReader = OttoUriReader { uri -> Buffer().write(contents.getValue(uri)) },
        clock = clock,
    )

    @Test
    fun `Otto's message is kept under its id in the archive and deleted from the inbox`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        realtimeDatabase.set("inbox/$DEVICE_ID/-m1", ottoMessage(id = "1793100000123-0000", text = "Started."))
        realtimeDatabase.set("inbox/$DEVICE_ID/-s1", stop())
        answer = { _, _ -> CommandOutcome.Done(output = HISTORY_DONE) }

        backgroundScope.launch { ottoRepository.sync() }
        runCurrent()

        val stored = ottoDao.messages.value.sortedBy { message -> message.createdAt }.single()
        assertEquals("1793100000123-0000", stored.id)
        assertEquals(ChatRole.Assistant, stored.role)
        assertEquals("task-1", stored.taskId)
        assertNull(realtimeDatabase.get("inbox/$DEVICE_ID/-m1"))
        assertNotNull(realtimeDatabase.get("inbox/$DEVICE_ID/-s1"))
    }

    @Test
    fun `the history is fetched page by page once`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        answer = { _, args ->
            if (args["before"] == null) {
                CommandOutcome.Done(output = HISTORY_NEWEST)
            } else {
                CommandOutcome.Done(output = HISTORY_OLDEST)
            }
        }

        backgroundScope.launch { ottoRepository.sync() }
        runCurrent()

        val ids = ottoDao.messages.value.sortedBy { message -> message.createdAt }.map { message -> message.id }
        assertEquals(listOf("1000-0000", "2000-0000", "3000-0000"), ids)
        assertEquals(2, ran.count { (name, _) -> name == CommandName.OttoHistory })
        assertEquals("phone", ottoDao.messages.value.sortedBy { message -> message.createdAt }.last().source)
    }

    @Test
    fun `a photo is put in the uploads of the computer it is for`() = runTest {
        val photo = OttoPhoto(name = "IMG_1.jpg", mime = "image/jpeg", bytes = byteArrayOf(1, 2, 3))

        val id = ottoRepository.uploadPhotoTo(macId = MAC_ID, photo = photo)

        val node = realtimeDatabase.get("uploads/$MAC_ID/$id") as JsonObject
        assertEquals("IMG_1.jpg", node.getValue("name").jsonPrimitive.content)
        assertEquals("image/jpeg", node.getValue("mime").jsonPrimitive.content)
        assertEquals("AQID", node.getValue("data").jsonPrimitive.content)
        assertEquals(DEVICE_ID, node.getValue("deviceId").jsonPrimitive.content)
    }

    private fun fileOf(
        id: String,
        size: Int,
        uri: String = "content://doc/$id",
    ): OttoUpload {
        contents[uri] = ByteArray(size) { index -> (index * 7 + 3).toByte() }
        return OttoUpload(id = id, uri = uri, name = "log.zip", mime = "application/zip", size = size.toLong())
    }

    @Test
    fun `a file writes its meta first then every chunk in order and the node holds no data`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        writes.clear()
        val file = fileOf(id = "f1", size = 262_144 * 2 + 1000)

        val fractions = ottoRepository.uploadFileTo(macId = MAC_ID, file = file).toList()

        assertEquals(listOf(0f, 1f / 3, 2f / 3, 1f), fractions)
        val base = "uploads/$MAC_ID/f1"
        assertEquals(
            listOf(base, "$base/chunks/000", "$base/chunks/001", "$base/chunks/002"),
            writes.filterNot { path -> path.endsWith("/lastChunkAt") },
        )
        assertNotNull(realtimeDatabase.get("$base/lastChunkAt"))
        val node = realtimeDatabase.get(base) as JsonObject
        assertEquals(DEVICE_ID, node.getValue("deviceId").jsonPrimitive.content)
        assertEquals("log.zip", node.getValue("name").jsonPrimitive.content)
        assertEquals("application/zip", node.getValue("mime").jsonPrimitive.content)
        assertEquals(file.size, node.getValue("size").jsonPrimitive.content.toLong())
        assertEquals(3, node.getValue("chunkCount").jsonPrimitive.content.toInt())
        assertEquals(BASELINE, node.getValue("createdAt").jsonPrimitive.content.toLong())
        assertNull(node["data"])
        assertNull(node["storagePath"])
        val bytes = contents.getValue(file.uri)
        assertEquals(bytes.toByteString().sha256().hex(), node.getValue("sha256").jsonPrimitive.content)
        val chunks = node.getValue("chunks") as JsonObject
        val sizes = listOf("000", "001", "002").map { key ->
            Base64.decode(chunks.getValue(key).jsonPrimitive.content).size
        }
        assertEquals(listOf(262_144, 262_144, 1000), sizes)
        val joined = listOf("000", "001", "002").flatMap { key ->
            Base64.decode(chunks.getValue(key).jsonPrimitive.content).toList()
        }
        assertEquals(bytes.toList(), joined)
    }

    @Test
    fun `a file of exactly one chunk has one chunk and 20 MB has eighty`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        val one = fileOf(id = "f4", size = 262_144)
        ottoRepository.uploadFileTo(macId = MAC_ID, file = one).toList()
        assertEquals(
            1,
            ((realtimeDatabase.get("uploads/$MAC_ID/f4") as JsonObject)["chunkCount"] as JsonPrimitive).content.toInt(),
        )

        val big = fileOf(id = "f5", size = 20_971_520)
        ottoRepository.uploadFileTo(macId = MAC_ID, file = big).toList()
        val node = realtimeDatabase.get("uploads/$MAC_ID/f5") as JsonObject
        assertEquals(80, node.getValue("chunkCount").jsonPrimitive.content.toInt())
        assertNotNull((node.getValue("chunks") as JsonObject)["079"])
    }

    @Test
    fun `a file over 20 MB is refused before anything is read or written`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        writes.clear()
        val file = OttoUpload(id = "f6", uri = "content://none", name = "big.bin", mime = "x/y", size = 20_971_521L)

        assertFails {
            ottoRepository.uploadFileTo(
                macId = MAC_ID,
                file = file,
            ).toList()
        }
        assertTrue(writes.isEmpty())
    }

    @Test
    fun `rules that refuse the upload's last chunk time do not fail it`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        val file = fileOf(id = "f7", size = 262_144 + 5)
        fakeDatabase.deny("uploads/$MAC_ID/f7/lastChunkAt")

        val fractions = ottoRepository.uploadFileTo(macId = MAC_ID, file = file).toList()

        assertEquals(1f, fractions.last())
    }

    @Test
    fun `a failing chunk is tried three times then the upload fails and its node is deleted`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        writes.clear()
        val file = fileOf(id = "f2", size = 262_144 + 5)
        fakeDatabase.deny("uploads/$MAC_ID/f2/chunks/001")

        assertFails {
            ottoRepository.uploadFileTo(
                macId = MAC_ID,
                file = file,
            ).toList()
        }
        assertEquals(3, writes.count { path -> path.endsWith("/chunks/001") })
        assertEquals(1, writes.count { path -> path.endsWith("/chunks/000") })
        assertNull(realtimeDatabase.get("uploads/$MAC_ID/f2"))
    }

    @Test
    fun `an upload taken back leaves the database`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        val file = fileOf(id = "f7", size = 10)
        ottoRepository.uploadFileTo(macId = MAC_ID, file = file).toList()
        assertNotNull(realtimeDatabase.get("uploads/$MAC_ID/f7"))

        ottoRepository.discardUpload(macId = MAC_ID, id = file.id)

        assertNull(realtimeDatabase.get("uploads/$MAC_ID/f7"))
    }

    @Test
    fun `an owner's message from the inbox keeps the message it answers`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        realtimeDatabase.set(
            "inbox/$DEVICE_ID/-m1",
            buildJsonObject {
                put("kind", "otto")
                put("macId", MAC_ID)
                put("mac", "MacBook Pro")
                put("sessionId", "o1")
                put("accountId", "")
                put("alias", "personal")
                put("project", "Otto")
                put("title", "You")
                put("text", "Bunu da")
                put("messageId", "1793101000000-0000")
                put("role", "owner")
                put(
                    "replyTo",
                    buildJsonObject {
                        put("messageId", "1793100900000-0000")
                        put("text", "Quoted")
                        put("author", "otto")
                    },
                )
                put("createdAt", 1)
            },
        )
        answer = { _, _ -> CommandOutcome.Done(output = HISTORY_DONE) }

        backgroundScope.launch { ottoRepository.sync() }
        runCurrent()

        val reply = ottoDao.messages.value.sortedBy { message -> message.createdAt }.single()
        assertEquals("1793100900000-0000", reply.replyToId)
        assertEquals("otto", reply.replyToAuthor)
        assertNull(reply.replyToTaskId)
    }

    @Test
    fun `a local Otto is never the one the chat is with and shows its state alone`() = runTest {
        realtimeDatabase.set("assistant/heron", assistant(macId = "heron", mac = "Quiet Heron", updatedAt = 1))
        realtimeDatabase.set(
            "assistant/work",
            assistant(macId = "work", mac = "Work Mac", updatedAt = 9, isLocal = true),
        )

        ottoRepository.chooseManager(macId = "work")
        val shown = ottoRepository.assistant().first()
        val managers = ottoRepository.managers().first()

        assertEquals("heron", shown?.macId)
        assertEquals(listOf("heron"), managers.map { manager -> manager.macId })
        assertEquals(setOf("heron"), ottoRepository.assistantMacIds().first())
        assertEquals(mapOf("work" to OttoSharedLocal.Idle), ottoRepository.localOttos().first())
    }

    private suspend fun waiting(): Map<String, Int> {
        return ottoRepository.managers().first().associate { manager -> manager.macId to manager.waiting }
    }

    @Test
    fun `a manager waits on the owner while its newest word asks and an old one counts for the current`() = runTest {
        realtimeDatabase.set("assistant/heron", assistant(macId = "heron", updatedAt = 2))
        realtimeDatabase.set("assistant/otter", assistant(macId = "otter", updatedAt = 1))
        val asks = """{"title":"Which agent?","keys":[{"label":"A","command":{"name":"tell","macId":"m"}}]}"""
        ottoDao.insertMessages(
            listOf(
                entity(id = "1", text = "old question", createdAt = 6, say = asks),
                entity(id = "2", text = "heron asks", createdAt = 2, macId = "heron", say = asks),
                entity(id = "3", text = "otter asked", createdAt = 3, macId = "otter", say = asks),
                entity(id = "4", text = "answered", createdAt = 4, macId = "otter", role = ChatRole.Owner),
                entity(id = "5", text = "work asks", createdAt = 5, macId = "otter", profile = "work", say = asks),
            ),
        )

        ottoRepository.chooseManager(macId = "heron")
        val atHeron = waiting()
        ottoRepository.chooseManager(macId = "otter")
        val atOtter = waiting()

        assertEquals(mapOf("heron" to 1, "otter" to 1), atHeron)
        assertEquals(mapOf("heron" to 1, "otter" to 2), atOtter)
    }

    @Test
    fun `Otto's message of the work chat keeps its profile from the inbox`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        realtimeDatabase.set(
            "inbox/$DEVICE_ID/-m1",
            ottoMessage(id = "1793100000123-0000", text = "Drafted.", taskId = null, profile = "work"),
        )
        answer = { _, _ -> CommandOutcome.Done(output = HISTORY_DONE) }
        backgroundScope.launch { ottoRepository.sync() }
        runCurrent()

        assertEquals("work", ottoDao.messages.value.single().profile)
        assertEquals(OttoProfile.Work, ottoDao.messages.value.single().toOttoMessage().profile)
    }

    private fun entity(
        id: String,
        text: String,
        createdAt: Long,
        taskId: String? = null,
        role: ChatRole = ChatRole.Assistant,
        profile: String? = null,
        macId: String? = null,
        say: String? = null,
    ): OttoMessageEntity {
        return OttoMessageEntity(
            id = id,
            role = role,
            text = text,
            taskId = taskId,
            source = null,
            createdAt = createdAt,
            delivery = OttoDelivery.Delivered,
            actionId = null,
            profile = profile,
            say = say,
            macId = macId,
        )
    }

    private fun assistant(
        macId: String = MAC_ID,
        mac: String = "MacBook Pro",
        updatedAt: Long = 1,
        isLocal: Boolean = false,
    ): JsonObject {
        return buildJsonObject {
            put("macId", macId)
            put("mac", mac)
            put("alias", "personal")
            put("state", "idle")
            if (isLocal) {
                put("local", true)
            }
            put("updatedAt", updatedAt)
        }
    }

    private fun ottoMessage(
        id: String,
        text: String,
        taskId: String? = "task-1",
        profile: String? = null,
    ): JsonObject {
        return buildJsonObject {
            put("kind", "otto")
            put("macId", MAC_ID)
            put("mac", "MacBook Pro")
            put("sessionId", "o1")
            put("accountId", "")
            put("alias", "personal")
            put("project", "Otto")
            put("title", "Otto")
            put("text", text)
            put("messageId", id)
            put("role", "assistant")
            taskId?.let { task -> put("taskId", task) }
            profile?.let { name -> put("profile", name) }
            put("createdAt", 1)
        }
    }

    private fun stop(): JsonObject {
        return buildJsonObject {
            put("kind", "stop")
            put("macId", MAC_ID)
            put("mac", "MacBook Pro")
            put("sessionId", "s1")
            put("accountId", "a1")
            put("alias", "personal")
            put("project", "otto")
            put("title", "otto: done")
            put("text", "Done.")
            put("createdAt", 1)
        }
    }

    private fun task(
        state: String,
        waitingOn: String? = null,
        workbench: String? = null,
        profile: String? = null,
        isLegacyWork: Boolean = false,
    ): JsonObject {
        return buildJsonObject {
            put("title", "Regress test")
            put("state", state)
            waitingOn?.let { line -> put("waitingOn", line) }
            workbench?.let { path -> put("workbench", path) }
            profile?.let { name -> put("profile", name) }
            if (isLegacyWork) {
                put("work", true)
            }
            put(
                "workers",
                buildJsonObject {
                    put(
                        "s1",
                        buildJsonObject {
                            put("macId", MAC_ID)
                            put("alias", "personal")
                            put("project", "Shopfront")
                            put("state", "working")
                        },
                    )
                },
            )
            put("createdAt", 1)
            put("updatedAt", 2)
        }
    }
}

private const val BASELINE = 1_000_000L
private const val DEVICE_ID = "d1"
private const val MAC_ID = "m1"
private const val HISTORY_DONE = """{"messages":[]}"""
private const val HISTORY_NEWEST =
    """{"messages":[{"id":"2000-0000","role":"assistant","text":"b","at":2000},""" +
        """{"id":"3000-0000","role":"owner","text":"c","source":"phone","at":3000}],"before":"2000-0000"}"""
private const val HISTORY_OLDEST = """{"messages":[{"id":"1000-0000","role":"owner","text":"a","at":1000}]}"""
