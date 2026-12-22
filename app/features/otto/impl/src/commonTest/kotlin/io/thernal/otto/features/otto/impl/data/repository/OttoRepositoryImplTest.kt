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
import io.thernal.otto.core.storage.api.data.stringKey
import io.thernal.otto.features.otto.impl.data.mapper.toOttoMessage
import io.thernal.otto.features.otto.impl.domain.model.OttoUpload
import io.thernal.otto.features.otto.impl.domain.model.OttoPhoto
import kotlinx.coroutines.flow.toList
import io.thernal.otto.features.otto.impl.domain.model.OttoReply
import io.thernal.otto.features.otto.impl.domain.model.OttoReplyAuthor
import io.thernal.otto.features.otto.impl.domain.model.OttoRole
import io.thernal.otto.features.otto.impl.domain.model.OttoTaskState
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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class OttoRepositoryImplTest { // TODO: Detekt [LargeClass: Class OttoRepositoryImplTest is too large. Consider splitting it into smaller pieces.]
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
    private var now = BASELINE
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
        screenLock = { true },
        signatureVerifier = { _, _, _ -> false },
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

        val stored = ottoRepository.messages(limit = 10, taskId = null).first().single()
        assertEquals("1793100000123-0000", stored.id)
        assertEquals(OttoRole.Assistant, stored.role)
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

        val ids = ottoRepository.messages(limit = 10, taskId = null).first().map { message -> message.id }
        assertEquals(listOf("1000-0000", "2000-0000", "3000-0000"), ids)
        assertEquals(2, ran.count { (name, _) -> name == CommandName.OttoHistory })
        assertEquals("phone", ottoRepository.messages(limit = 10, taskId = null).first().last().source)
    }

    @Test
    fun `a sent message shows at once and takes Otto's id once the Mac has it`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        answer = { name, _ ->
            if (name == CommandName.Tell) {
                CommandOutcome.Done(output = "5000-0000")
            } else {
                CommandOutcome.Unanswered
            }
        }

        assertTrue(ottoRepository.send(text = "Bu gün nə var?", taskId = "task-1"))

        val sent = ottoDao.messages.value.single()
        assertEquals("5000-0000", sent.id)
        assertEquals(OttoDelivery.Delivered, sent.delivery)
        assertEquals(mapOf("text" to "Bu gün nə var?", "taskId" to "task-1"), ran.single().second)
    }

    @Test
    fun `a photo is put in the uploads before the command that names it and the text stays clean`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        // The Mac, not the phone, deletes a photo it read: here it stays.
        answer = { _, _ -> CommandOutcome.Done(output = "6000-0000") }
        val photo = OttoPhoto(name = "IMG_1.jpg", mime = "image/jpeg", bytes = byteArrayOf(1, 2, 3))

        assertTrue(ottoRepository.send(text = "", taskId = null, photos = listOf(photo)))

        val node = realtimeDatabase.get("uploads/$MAC_ID/${ran.single().second.getValue("uploadIds")}") as JsonObject
        assertEquals("IMG_1.jpg", node.getValue("name").jsonPrimitive.content)
        assertEquals("image/jpeg", node.getValue("mime").jsonPrimitive.content)
        assertEquals("AQID", node.getValue("data").jsonPrimitive.content)
        assertEquals(DEVICE_ID, node.getValue("deviceId").jsonPrimitive.content)
        assertEquals("", ran.single().second.getValue("text"))
        assertEquals("[photo: IMG_1.jpg]", ottoDao.messages.value.single().text.trim())
    }

    @Test
    fun `a photo no Mac took is withdrawn and goes again with the retry`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        val photo = OttoPhoto(name = "a.jpg", mime = "image/jpeg", bytes = byteArrayOf(9))

        assertFalse(ottoRepository.send(text = "Look", taskId = null, photos = listOf(photo)))

        val failed = ottoDao.messages.value.single()
        assertEquals(OttoDelivery.Failed, failed.delivery)
        assertNull(realtimeDatabase.get("uploads/$MAC_ID/${ran.single().second.getValue("uploadIds")}"))

        answer = { _, _ -> CommandOutcome.Done(output = "6100-0000") }
        assertTrue(ottoRepository.resend(id = failed.id))

        assertEquals("Look", ran.last().second.getValue("text"))
        assertNotNull(ran.last().second["uploadIds"])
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

        val fractions = ottoRepository.uploadFile(file = file).toList()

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
        ottoRepository.uploadFile(file = one).toList()
        assertEquals(
            1,
            ((realtimeDatabase.get("uploads/$MAC_ID/f4") as JsonObject)["chunkCount"] as JsonPrimitive).content.toInt(),
        )

        val big = fileOf(id = "f5", size = 20_971_520)
        ottoRepository.uploadFile(file = big).toList()
        val node = realtimeDatabase.get("uploads/$MAC_ID/f5") as JsonObject
        assertEquals(80, node.getValue("chunkCount").jsonPrimitive.content.toInt())
        assertNotNull((node.getValue("chunks") as JsonObject)["079"])
    }

    @Test
    fun `a file over 20 MB is refused before anything is read or written`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        writes.clear()
        val file = OttoUpload(id = "f6", uri = "content://none", name = "big.bin", mime = "x/y", size = 20_971_521L)

        val failure = runCatching { ottoRepository.uploadFile(file = file).toList() }.exceptionOrNull() // TODO: Detekt [SuspendFunSwallowedCancellation: The `runCatching` has suspend call inside. You should either use specific `try-catch` only catching exception that you are expecting or rethrow the `CancellationException` if already caught.]

        assertNotNull(failure)
        assertTrue(writes.isEmpty())
    }

    @Test
    fun `rules that refuse the upload's last chunk time do not fail it`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        val file = fileOf(id = "f7", size = 262_144 + 5)
        fakeDatabase.deny("uploads/$MAC_ID/f7/lastChunkAt")

        val fractions = ottoRepository.uploadFile(file = file).toList()

        assertEquals(1f, fractions.last())
    }

    @Test
    fun `a failing chunk is tried three times then the upload fails and its node is deleted`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        writes.clear()
        val file = fileOf(id = "f2", size = 262_144 + 5)
        fakeDatabase.deny("uploads/$MAC_ID/f2/chunks/001")

        val failure = runCatching { ottoRepository.uploadFile(file = file).toList() }.exceptionOrNull() // TODO: Detekt [SuspendFunSwallowedCancellation: The `runCatching` has suspend call inside. You should either use specific `try-catch` only catching exception that you are expecting or rethrow the `CancellationException` if already caught.]

        assertNotNull(failure)
        assertEquals(3, writes.count { path -> path.endsWith("/chunks/001") })
        assertEquals(1, writes.count { path -> path.endsWith("/chunks/000") })
        assertNull(realtimeDatabase.get("uploads/$MAC_ID/f2"))
    }

    @Test
    fun `a file taken off the draft leaves the database`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        val file = fileOf(id = "f7", size = 10)
        ottoRepository.uploadFile(file = file).toList()
        assertNotNull(realtimeDatabase.get("uploads/$MAC_ID/f7"))

        ottoRepository.discardFile(file = file)

        assertNull(realtimeDatabase.get("uploads/$MAC_ID/f7"))
    }

    @Test
    fun `the tell names the uploaded file and photo and a failed tell keeps the file and withdraws the photo`() =
        runTest {
            realtimeDatabase.set("assistant", assistant())
            val photo = OttoPhoto(name = "p.jpg", mime = "image/jpeg", bytes = byteArrayOf(1))
            val file = fileOf(id = "f3", size = 5)
            ottoRepository.uploadFile(file = file).toList()

            assertFalse(ottoRepository.send(text = "Here", taskId = null, photos = listOf(photo), files = listOf(file)))

            val failed = ottoDao.messages.value.single()
            assertEquals(OttoDelivery.Failed, failed.delivery)
            assertEquals("Here\n\n[photo: p.jpg]\n\n[file: log.zip (5 B)]", failed.text)
            assertNotNull(realtimeDatabase.get("uploads/$MAC_ID/f3"))
            val photoId = ran.single().second.getValue("uploadIds").split(",").last()
            assertNull(realtimeDatabase.get("uploads/$MAC_ID/$photoId"))

            answer = { _, _ -> CommandOutcome.Done(output = "6300-0000") }
            assertTrue(ottoRepository.resend(id = failed.id))

            val ids = ran.last().second.getValue("uploadIds").split(",")
            assertEquals(2, ids.size)
            assertEquals("f3", ids.first())
            assertNotNull(realtimeDatabase.get("uploads/$MAC_ID/f3"))
            assertEquals("Here", ran.last().second.getValue("text"))
        }

    @Test
    fun `a reply shows its quote at once and goes out as flat strings without an absent task`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        answer = { _, _ -> CommandOutcome.Done(output = "7000-0000") }

        val reply = OttoReply(
            messageId = "100-0000",
            text = "The sign-out button",
            author = OttoReplyAuthor.Otto,
            taskId = "t1",
        )
        assertTrue(ottoRepository.send(text = "Bunu da", taskId = "t1", replyTo = reply))
        assertTrue(
            ottoRepository.send(
                text = "Yenə",
                taskId = null,
                replyTo = reply.copy(taskId = null, author = OttoReplyAuthor.Worker),
            ),
        )

        assertEquals(
            mapOf(
                "text" to "Bunu da",
                "taskId" to "t1",
                "replyToId" to "100-0000",
                "replyToText" to "The sign-out button",
                "replyToAuthor" to "otto",
                "replyToTaskId" to "t1",
            ),
            ran.first().second,
        )
        assertEquals(
            mapOf(
                "text" to "Yenə",
                "replyToId" to "100-0000",
                "replyToText" to "The sign-out button",
                "replyToAuthor" to "worker",
            ),
            ran.last().second,
        )
        assertEquals(
            reply,
            ottoDao.messages.value.first().toOttoMessage().replyTo?.copy(author = OttoReplyAuthor.Otto),
        )
    }

    @Test
    fun `a reply that did not go keeps its quote for the retry`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        val reply = OttoReply(messageId = "100-0000", text = "Quoted", author = OttoReplyAuthor.Owner, taskId = null)

        assertFalse(ottoRepository.send(text = "Salam", taskId = null, replyTo = reply))

        val failed = ottoDao.messages.value.single()
        assertEquals(OttoDelivery.Failed, failed.delivery)
        assertEquals(reply, failed.toOttoMessage().replyTo)

        answer = { _, _ -> CommandOutcome.Done(output = "8000-0000") }
        assertTrue(ottoRepository.resend(id = failed.id))

        assertEquals("100-0000", ran.last().second["replyToId"])
        assertEquals("Quoted", ottoDao.messages.value.single().replyToText)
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

        val reply = ottoRepository.messages(limit = 10, taskId = null).first().single().replyTo
        assertEquals("1793100900000-0000", reply?.messageId)
        assertEquals(OttoReplyAuthor.Otto, reply?.author)
        assertNull(reply?.taskId)
    }

    @Test
    fun `a message Otto's Mac did not take can be sent again`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        assertFalse(ottoRepository.send(text = "Salam", taskId = null))
        val failed = ottoDao.messages.value.single()
        assertEquals(OttoDelivery.Failed, failed.delivery)

        answer = { _, _ -> CommandOutcome.Done(output = "6000-0000") }

        assertTrue(ottoRepository.resend(id = failed.id))
        assertEquals("6000-0000", ottoDao.messages.value.single().id)
    }

    @Test
    fun `the tasks are kept as the Mac shows them`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        answer = { _, _ -> CommandOutcome.Done(output = HISTORY_DONE) }
        realtimeDatabase.set("tasks/task-1", task(state = "running"))

        backgroundScope.launch { ottoRepository.sync() }
        runCurrent()
        realtimeDatabase.set("tasks/task-1", task(state = "waiting"))
        runCurrent()

        val task = ottoRepository.tasks().first().single()
        assertEquals(OttoTaskState.Waiting, task.state)
        assertEquals("s1", task.workers.single().sessionId)
        assertNull(task.waitingOn)
    }

    @Test
    fun `what Otto waits on and the workbench are kept`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        answer = { _, _ -> CommandOutcome.Done(output = HISTORY_DONE) }
        realtimeDatabase.set(
            "tasks/task-1",
            task(state = "waiting", waitingOn = "which branch the release goes from", workbench = "wb/release"),
        )

        backgroundScope.launch { ottoRepository.sync() }
        runCurrent()

        val task = ottoRepository.tasks().first().single()
        assertEquals("which branch the release goes from", task.waitingOn)
        assertEquals("wb/release", task.workbench)
    }

    @Test
    fun `each task's newest message is found whatever its role`() = runTest {
        ottoDao.insertMessages(
            listOf(
                entity(id = "1", text = "first", createdAt = 1000, taskId = "a"),
                entity(id = "2", text = "second", createdAt = 2000, taskId = "a", role = ChatRole.Owner),
                entity(id = "3", text = "other", createdAt = 1500, taskId = "b"),
                entity(id = "4", text = "chat", createdAt = 3000, taskId = null),
            ),
        )

        val newest = ottoRepository.newestMessages().first()

        assertEquals(mapOf("a" to "second", "b" to "other"), newest.mapValues { (_, message) -> message.text })
    }

    @Test
    fun `unread counts Otto's and the daemon's messages after the baseline and after what was read`() = runTest {
        ottoDao.insertMessages(
            listOf(
                entity(id = "1", text = "before", createdAt = BASELINE - 1, taskId = "a"),
                entity(id = "2", text = "new", createdAt = BASELINE + 10, taskId = "a"),
                entity(id = "3", text = "event", createdAt = BASELINE + 20, taskId = "a", role = ChatRole.Event),
                entity(id = "4", text = "mine", createdAt = BASELINE + 30, taskId = "a", role = ChatRole.Owner),
                entity(id = "5", text = "new", createdAt = BASELINE + 15, taskId = "b"),
                entity(id = "6", text = "chat", createdAt = BASELINE + 40, taskId = null),
            ),
        )

        assertEquals(mapOf("a" to 2, "b" to 1), ottoRepository.unreadCounts().first())

        ottoRepository.markRead(taskId = "a", readAt = BASELINE + 10)

        assertEquals(mapOf("a" to 1, "b" to 1), ottoRepository.unreadCounts().first())

        ottoRepository.markRead(taskId = "a", readAt = BASELINE + 30)

        assertEquals(mapOf("b" to 1), ottoRepository.unreadCounts().first())
    }

    @Test
    fun `a task read up to a message is not unread again by an older one`() = runTest {
        ottoRepository.markRead(taskId = "a", readAt = BASELINE + 50)
        ottoRepository.markRead(taskId = "a", readAt = BASELINE + 10)
        ottoDao.insertMessages(listOf(entity(id = "1", text = "late history", createdAt = BASELINE + 20, taskId = "a")))

        assertEquals(emptyMap(), ottoRepository.unreadCounts().first())
        assertEquals(BASELINE + 50, ottoDao.readAt(taskId = "a"))
    }

    @Test
    fun `the baseline is the first moment unread was counted`() = runTest {
        ottoRepository.unreadCounts().first()
        now = BASELINE + 1_000
        ottoDao.insertMessages(listOf(entity(id = "1", text = "new", createdAt = BASELINE + 500, taskId = "a")))

        assertEquals(mapOf("a" to 1), ottoRepository.unreadCounts().first())
    }

    @Test
    fun `the search finds the words anywhere in the history and a percent sign as itself`() = runTest {
        ottoDao.insertMessages(
            listOf(
                entity(id = "1000-0000", text = "Disk at 90% full", createdAt = 1000),
                entity(id = "2000-0000", text = "disk cleaned", createdAt = 2000),
                entity(id = "3000-0000", text = "Nothing here", createdAt = 3000),
            ),
        )

        assertEquals(
            listOf("2000-0000", "1000-0000"),
            ottoRepository.search(query = "DISK", limit = 10).first().map { message -> message.id },
        )
        assertEquals(
            listOf("1000-0000"),
            ottoRepository.search(query = "90%", limit = 10).first().map { message -> message.id },
        )
        assertEquals(2, ottoRepository.countSince(createdAt = 2000, taskId = null))
    }

    @Test
    fun `a waiting task is news whatever its profile and the active profile`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        realtimeDatabase.set("tasks/task-1", task(state = "waiting", profile = "work"))
        answer = { _, _ -> CommandOutcome.Done(output = HISTORY_DONE) }
        backgroundScope.launch { ottoRepository.sync() }
        runCurrent()

        assertTrue(ottoRepository.hasTaskNews().first())

        ottoRepository.setProfile(OttoProfile.Personal)

        assertTrue(ottoRepository.hasTaskNews().first())
    }

    @Test
    fun `a task of the work profile keeps it and a legacy work flag reads as work`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        realtimeDatabase.set("tasks/new", task(state = "running", profile = "work"))
        realtimeDatabase.set("tasks/legacy", task(state = "running", isLegacyWork = true))
        realtimeDatabase.set("tasks/home", task(state = "running"))
        realtimeDatabase.set("tasks/unknown", task(state = "running", profile = "side-gig"))
        answer = { _, _ -> CommandOutcome.Done(output = HISTORY_DONE) }
        backgroundScope.launch { ottoRepository.sync() }
        runCurrent()

        val profiles = ottoRepository.tasks().first().associate { task -> task.id to task.profile }

        assertEquals(
            mapOf(
                "new" to OttoProfile.Work,
                "legacy" to OttoProfile.Work,
                "home" to OttoProfile.Personal,
                "unknown" to OttoProfile.Personal,
            ),
            profiles,
        )
    }

    @Test
    fun `the profile is personal until switched and the old mode key is ignored`() = runTest {
        keyValueStore.set(key = stringKey("otto_mode"), value = "Work")

        assertEquals(OttoProfile.Personal, ottoRepository.profile().first())

        ottoRepository.setProfile(OttoProfile.Work)

        assertEquals(OttoProfile.Work, ottoRepository.profile().first())
    }

    @Test
    fun `the main chat shows only the active profile's messages and a thread's are kept apart`() = runTest {
        ottoDao.insertMessages(
            listOf(
                entity(id = "1", text = "home", createdAt = 1),
                entity(id = "2", text = "work", createdAt = 2, profile = "work"),
                entity(id = "3", text = "thread", createdAt = 3, taskId = "a"),
            ),
        )

        val personal = ottoRepository.messages(limit = 10, taskId = null).first().map { message -> message.text }
        ottoRepository.setProfile(OttoProfile.Work)
        val work = ottoRepository.messages(limit = 10, taskId = null).first().map { message -> message.text }

        assertEquals(listOf("home", "thread"), personal)
        assertEquals(listOf("work", "thread"), work)
        val thread = ottoRepository.messages(limit = 10, taskId = "a").first().map { message -> message.text }
        assertEquals(listOf("thread"), thread)
    }

    @Test
    fun `the main chat shows the chosen manager's messages and those kept before managers were told apart`() = runTest {
        realtimeDatabase.set("assistant/heron", assistant(macId = "heron", mac = "Quiet Heron", updatedAt = 2))
        realtimeDatabase.set("assistant/otter", assistant(macId = "otter", mac = "Amber Otter", updatedAt = 1))
        ottoDao.insertMessages(
            listOf(
                entity(id = "1", text = "before", createdAt = 1),
                entity(id = "2", text = "heron", createdAt = 2, macId = "heron"),
                entity(id = "3", text = "otter", createdAt = 3, macId = "otter"),
            ),
        )

        ottoRepository.chooseManager(macId = "otter")
        val otter = ottoRepository.messages(limit = 10, taskId = null).first().map { message -> message.text }
        val managers = ottoRepository.managers().first()
        ottoRepository.chooseManager(macId = "heron")
        val heron = ottoRepository.messages(limit = 10, taskId = null).first().map { message -> message.text }

        assertEquals(listOf("before", "otter"), otter)
        assertEquals(listOf("before", "heron"), heron)
        assertEquals(listOf("otter"), managers.filter { manager -> manager.isCurrent }.map { manager -> manager.macId })
        assertEquals(setOf("Quiet Heron", "Amber Otter"), managers.map { manager -> manager.computer }.toSet())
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
        val atHeron = ottoRepository.waiting().first()
        ottoRepository.chooseManager(macId = "otter")
        val atOtter = ottoRepository.waiting().first()

        assertEquals(mapOf("heron" to 1, "otter" to 1), atHeron)
        assertEquals(mapOf("heron" to 1, "otter" to 2), atOtter)
    }

    @Test
    fun `a message sent in the main chat is with the chosen manager and one in a thread with none`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        answer = { _, _ -> CommandOutcome.Done(output = "5000-0000") }
        ottoRepository.chooseManager(macId = MAC_ID)

        assertTrue(ottoRepository.send(text = "Salam", taskId = null))
        answer = { _, _ -> CommandOutcome.Done(output = "6000-0000") }
        assertTrue(ottoRepository.send(text = "In the thread", taskId = "task-1"))

        assertEquals(listOf(MAC_ID, null), ottoDao.messages.value.map { message -> message.macId })
    }

    @Test
    fun `each profile's newest main chat line is exposed`() = runTest {
        ottoDao.insertMessages(
            listOf(
                entity(id = "1", text = "home old", createdAt = 1),
                entity(id = "2", text = "home new", createdAt = 4),
                entity(id = "3", text = "work only", createdAt = 3, profile = "work"),
                entity(id = "4", text = "a thread", createdAt = 9, taskId = "a"),
            ),
        )

        val newest = ottoRepository.newestMainMessages().first().mapValues { (_, message) -> message.text }

        assertEquals(mapOf(OttoProfile.Personal to "home new", OttoProfile.Work to "work only"), newest)
    }

    @Test
    fun `a message sent in the work chat is stored and sent with the work profile`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        answer = { _, _ -> CommandOutcome.Done(output = "5000-0000") }
        ottoRepository.setProfile(OttoProfile.Work)

        assertTrue(ottoRepository.send(text = "Release notes?", taskId = null))

        assertEquals("work", ottoDao.messages.value.single().profile)
        assertEquals(mapOf("text" to "Release notes?", "profile" to "work"), ran.single().second)
    }

    @Test
    fun `a message sent in the personal chat or in a thread names no profile`() = runTest {
        realtimeDatabase.set("assistant", assistant())
        answer = { _, _ -> CommandOutcome.Done(output = "5000-0000") }

        assertTrue(ottoRepository.send(text = "Salam", taskId = null))
        ottoRepository.setProfile(OttoProfile.Work)
        answer = { _, _ -> CommandOutcome.Done(output = "6000-0000") }
        assertTrue(ottoRepository.send(text = "In the thread", taskId = "task-1"))

        assertEquals(listOf(null, null), ottoDao.messages.value.map { message -> message.profile })
        assertEquals(
            listOf(mapOf("text" to "Salam"), mapOf("text" to "In the thread", "taskId" to "task-1")),
            ran.map { (_, args) -> args },
        )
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
