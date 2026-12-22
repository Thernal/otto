package io.thernal.otto.features.otto.impl.data.source

import androidx.room.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import io.thernal.otto.core.protocol.ActionState
import io.thernal.otto.core.protocol.ChatRole
import io.thernal.otto.core.protocol.TaskState
import io.thernal.otto.features.otto.impl.data.model.NO_HUE
import io.thernal.otto.features.otto.impl.data.model.OttoFileEntity
import io.thernal.otto.features.otto.impl.domain.model.OttoDelivery
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSTemporaryDirectory
import platform.posix.getenv
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * The upgrade the phones take: a database as prod 0.1.0 left it — version 4, made from its committed schema — opened at
 * version 5, and again from version 5 to 6, which adds a message's file and the table of saved files, and from 6 to 7,
 * which adds the message an owner's message answers (`replyTo…`), and from 7 to 8 — the manual migration, from the
 * list the platform builders use — where `isWork` becomes `profile` and a message may name one. Room checks the migrated tables against the entities
 * when it opens them; every row is still there, a task
 * has no hue yet and a message is about no task. On the simulator, where Room runs on the real SQLite (the host tests
 * have no SQLite to load).
 */
class OttoDatabaseMigrationTest {
    private val path: Path = "${NSTemporaryDirectory()}otto-migration-${Random.nextLong().toULong()}.db".toPath()

    @AfterTest
    fun deleteDatabase() {
        listOf("", "-wal", "-shm", "-journal").forEach { suffix ->
            FileSystem.SYSTEM.delete("$path$suffix".toPath(), mustExist = false)
        }
    }

    @Test
    fun `a version 4 database opens at the latest version with every row kept`() = runTest {
        createVersion(version = 4)

        val database = Room.databaseBuilder<OttoDatabase>(name = path.toString())
            .withManualMigrations()
            .setDriver(BundledSQLiteDriver())
            .build()
        val dao = database.ottoDao()

        val task = assertNotNull(dao.task(id = "task-1"))
        assertEquals(expected = "Ship the colours", actual = task.title)
        assertEquals(expected = TaskState.Running, actual = task.state)
        assertEquals(expected = NO_HUE, actual = task.hue)

        val message = assertNotNull(dao.message(id = "message-1"))
        assertEquals(expected = "On it.", actual = message.text)
        assertEquals(expected = ChatRole.Assistant, actual = message.role)
        assertEquals(expected = OttoDelivery.Delivered, actual = message.delivery)
        assertEquals(expected = "task-1", actual = message.taskId)
        assertNull(message.aboutTaskId)
        assertNull(message.replyToId)

        val action = dao.observeActions().first().single()
        assertEquals(expected = ActionState.Open, actual = action.state)
        assertEquals(expected = "kid-1", actual = action.kid)
        assertEquals(expected = "c2lnbmF0dXJl", actual = action.signature)

        assertEquals(expected = 7L, actual = dao.readAt(taskId = "task-1"))

        dao.upsertTasks(listOf(task.copy(hue = 2)))
        assertEquals(expected = 2, actual = dao.task(id = "task-1")?.hue)
        database.close()

        assertEquals(expected = 9L, actual = userVersion())
    }

    @Test
    fun `a version 5 database opens at version 6 with every row kept and a file can be stored`() = runTest {
        createVersion(version = 5)

        val database = Room.databaseBuilder<OttoDatabase>(name = path.toString())
            .withManualMigrations()
            .setDriver(BundledSQLiteDriver())
            .build()
        val dao = database.ottoDao()

        val message = assertNotNull(dao.message(id = "message-1"))
        assertEquals(expected = "On it.", actual = message.text)
        assertNull(message.fileId)
        assertEquals(expected = 2, actual = assertNotNull(dao.task(id = "task-1")).hue)

        dao.insertMessages(
            listOf(message.copy(id = "message-2", fileId = "file-1", fileName = "spec.md", fileSize = 9)),
        )
        assertEquals(expected = "spec.md", actual = dao.message(id = "message-2")?.fileName)
        dao.upsertFile(OttoFileEntity(fileId = "file-1", path = "/files/spec.md", savedAt = 8))
        assertEquals(expected = "/files/spec.md", actual = dao.file(fileId = "file-1")?.path)
        database.close()

        assertEquals(expected = 9L, actual = userVersion())
    }

    @Test
    fun `a version 6 database opens at version 7 with its messages as plain ones and a reply can be kept`() = runTest {
        createVersion(version = 6)

        val database = Room.databaseBuilder<OttoDatabase>(name = path.toString())
            .withManualMigrations()
            .setDriver(BundledSQLiteDriver())
            .build()
        val dao = database.ottoDao()

        val message = assertNotNull(dao.message(id = "message-1"))
        assertEquals(expected = "task-1", actual = message.aboutTaskId)
        assertEquals(expected = "spec.md", actual = message.fileName)
        assertNull(message.replyToId)
        assertNull(message.replyToText)
        assertNull(message.replyToAuthor)
        assertNull(message.replyToTaskId)

        dao.insertMessages(
            listOf(
                message.copy(
                    id = "message-2",
                    role = ChatRole.Owner,
                    fileId = null,
                    fileName = null,
                    fileMime = null,
                    fileSize = null,
                    replyToId = "message-1",
                    replyToText = "On it.",
                    replyToAuthor = "otto",
                    replyToTaskId = "task-1",
                ),
            ),
        )
        val answered = assertNotNull(dao.message(id = "message-2"))
        assertEquals(expected = "message-1", actual = answered.replyToId)
        assertEquals(expected = "otto", actual = answered.replyToAuthor)
        database.close()

        assertEquals(expected = 9L, actual = userVersion())
    }

    @Test
    fun `a version 7 database opens at the latest version with its tasks' profiles from isWork and every row kept`() =
        runTest {
            createVersion(version = 7)

            val database = Room.databaseBuilder<OttoDatabase>(name = path.toString())
                .withManualMigrations()
                .setDriver(BundledSQLiteDriver())
                .build()
            val dao = database.ottoDao()

            val work = assertNotNull(dao.task(id = "task-1"))
            assertEquals(expected = "work", actual = work.profile)
            assertEquals(expected = "Ship the colours", actual = work.title)
            assertEquals(expected = TaskState.Waiting, actual = work.state)
            assertEquals(expected = "which branch", actual = work.waitingOn)
            assertEquals(expected = 3, actual = work.hue)
            assertEquals(expected = 2L, actual = work.updatedAt)
            val personal = assertNotNull(dao.task(id = "task-2"))
            assertEquals(expected = "personal", actual = personal.profile)
            assertEquals(expected = NO_HUE, actual = personal.hue)
            assertEquals(expected = 2, actual = dao.allTasks().size)

            val message = assertNotNull(dao.message(id = "message-1"))
            assertEquals(expected = "On it.", actual = message.text)
            assertNull(message.profile)
            val reply = assertNotNull(dao.message(id = "message-2"))
            assertEquals(expected = "message-1", actual = reply.replyToId)
            assertNull(reply.profile)
            assertEquals(
                expected = 2,
                actual = dao.observeLatest(limit = 10, profile = "personal", macId = null).first().size,
            )
            assertEquals(expected = 7L, actual = dao.readAt(taskId = "task-1"))

            dao.insertMessages(listOf(message.copy(id = "message-3", taskId = null, profile = "work")))
            assertEquals(expected = "work", actual = dao.message(id = "message-3")?.profile)
            database.close()

            assertEquals(expected = 9L, actual = userVersion())
        }

    @Test
    fun `a version 8 database opens at the latest version with its messages plain and a say kept`() = runTest {
        createVersion(version = 8)

        val database = Room.databaseBuilder<OttoDatabase>(name = path.toString())
            .withManualMigrations()
            .setDriver(BundledSQLiteDriver())
            .build()
        val dao = database.ottoDao()

        val message = assertNotNull(dao.message(id = "message-1"))
        assertNull(message.say)

        dao.insertMessages(listOf(message.copy(id = "message-3", say = "{\"title\":\"Sent\"}")))
        assertEquals(expected = "{\"title\":\"Sent\"}", actual = dao.message(id = "message-3")?.say)
        database.close()

        assertEquals(expected = 10L, actual = userVersion())
    }

    @Test
    fun `a version 9 database opens at version 10 with its messages in every manager's chat`() = runTest {
        createVersion(version = 9)

        val database = Room.databaseBuilder<OttoDatabase>(name = path.toString())
            .withManualMigrations()
            .setDriver(BundledSQLiteDriver())
            .build()
        val dao = database.ottoDao()

        suspend fun shown(macId: String): Int {
            return dao.observeLatest(limit = 10, profile = "personal", macId = macId).first().size
        }
        val message = assertNotNull(dao.message(id = "message-1"))
        assertNull(message.macId)
        assertEquals(expected = 1, actual = shown(macId = "mac-1"))

        dao.insertMessages(listOf(message.copy(id = "message-3", createdAt = 4, macId = "mac-2")))
        assertEquals(expected = 1, actual = shown(macId = "mac-1"))
        assertEquals(expected = 2, actual = shown(macId = "mac-2"))
        database.close()

        assertEquals(expected = 10L, actual = userVersion())
    }

    /** The tables, indices and Room's identity as `<version>.json` has them, at that user_version, with a row in each table. */
    private fun createVersion(version: Int) {
        val schema = schema(version = version)
        BundledSQLiteDriver().open(path.toString()).use { connection ->
            schema.getValue("entities").jsonArray.forEach { element ->
                val entity = element.jsonObject
                val table = entity.getValue("tableName").jsonPrimitive.content
                connection.execTableSql(sql = entity.getValue("createSql").jsonPrimitive.content, table = table)
                entity["indices"]?.jsonArray?.forEach { index ->
                    val sql = index.jsonObject.getValue("createSql").jsonPrimitive.content
                    connection.execTableSql(sql = sql, table = table)
                }
            }
            schema.getValue("setupQueries").jsonArray.forEach { query ->
                connection.execSQL(query.jsonPrimitive.content)
            }
            connection.execSQL("PRAGMA user_version = $version")
            rows(version).forEach { row -> connection.execSQL(row) }
        }
    }

    private fun userVersion(): Long = BundledSQLiteDriver().open(path.toString()).use { connection ->
        connection.prepare("PRAGMA user_version").use { statement ->
            statement.step()
            statement.getLong(0)
        }
    }

    private fun SQLiteConnection.execTableSql(
        sql: String,
        table: String,
    ) {
        execSQL(sql.replace("\${TABLE_NAME}", table))
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun schema(version: Int): JsonObject {
        val directory = getenv(SCHEMAS_VARIABLE)?.toKString()
            ?: error("$SCHEMAS_VARIABLE is not set: the build passes Room's schema directory to the simulator")
        val text = FileSystem.SYSTEM.read("$directory/$DATABASE_CLASS/$version.json".toPath()) { readUtf8() }
        return Json.parseToJsonElement(text).jsonObject.getValue("database").jsonObject
    }

    private fun rows(version: Int): List<String> {
        return when (version) {
            4 -> VERSION_4_ROWS
            5 -> VERSION_5_ROWS
            7 -> VERSION_7_ROWS
            8, 9 -> VERSION_8_ROWS
            else -> VERSION_6_ROWS
        }
    }

    private companion object {
        const val SCHEMAS_VARIABLE = "OTTO_SCHEMAS"
        const val DATABASE_CLASS = "io.thernal.otto.features.otto.impl.data.source.OttoDatabase"

        val VERSION_8_ROWS = listOf(
            "INSERT INTO otto_message (id, role, text, createdAt, delivery) " +
                "VALUES ('message-1', 'Assistant', 'On it.', 3, 'Delivered')",
        )

        val VERSION_4_ROWS = listOf(
            "INSERT INTO otto_task (id, title, project, state, summary, waitingOn, workers, workbench, isWork, " +
                "createdAt, updatedAt) VALUES ('task-1', 'Ship the colours', 'otto', 'Running', NULL, NULL, '[]', " +
                "NULL, 0, 1, 2)",
            "INSERT INTO otto_message (id, role, text, taskId, source, createdAt, delivery, actionId) " +
                "VALUES ('message-1', 'Assistant', 'On it.', 'task-1', NULL, 3, 'Delivered', NULL)",
            "INSERT INTO otto_action (id, macId, mac, taskId, title, purpose, run, inputs, digest, state, result, " +
                "createdAt, expiresAt, updatedAt, kid, signature) VALUES ('action-1', 'mac-1', 'Home Mac', 'task-1', " +
                "'Run the tests', 'To check the build', '{}', NULL, 'digest-1', 'Open', NULL, 4, 5, 6, 'kid-1', " +
                "'c2lnbmF0dXJl')",
            "INSERT INTO otto_task_read (taskId, readAt) VALUES ('task-1', 7)",
        )

        /** Version 5 has the task's hue, and a message's task it is about. */
        val VERSION_5_ROWS = listOf(
            "INSERT INTO otto_task (id, title, project, state, summary, waitingOn, workers, workbench, isWork, " +
                "createdAt, updatedAt, hue) VALUES ('task-1', 'Ship the colours', 'otto', 'Running', NULL, NULL, " +
                "'[]', NULL, 0, 1, 2, 2)",
            "INSERT INTO otto_message (id, role, text, taskId, source, createdAt, delivery, actionId, aboutTaskId) " +
                "VALUES ('message-1', 'Assistant', 'On it.', 'task-1', NULL, 3, 'Delivered', NULL, NULL)",
        )

        /** Version 7 has the reply a message answers; a task is the employer's by `isWork`. */
        val VERSION_7_ROWS = listOf(
            "INSERT INTO otto_task (id, title, project, state, summary, waitingOn, workers, workbench, isWork, " +
                "createdAt, updatedAt, hue) VALUES ('task-1', 'Ship the colours', 'otto', 'Waiting', NULL, " +
                "'which branch', '[]', NULL, 1, 1, 2, 3)",
            "INSERT INTO otto_task (id, title, project, state, summary, waitingOn, workers, workbench, isWork, " +
                "createdAt, updatedAt, hue) VALUES ('task-2', 'Plan the trip', NULL, 'Running', NULL, NULL, " +
                "'[]', NULL, 0, 4, 5, -1)",
            "INSERT INTO otto_message (id, role, text, taskId, source, createdAt, delivery, actionId, aboutTaskId) " +
                "VALUES ('message-1', 'Assistant', 'On it.', NULL, NULL, 3, 'Delivered', NULL, 'task-1')",
            "INSERT INTO otto_message (id, role, text, taskId, source, createdAt, delivery, actionId, aboutTaskId, " +
                "replyToId, replyToText, replyToAuthor, replyToTaskId) VALUES ('message-2', 'Owner', 'Thanks', NULL, " +
                "'phone', 6, 'Delivered', NULL, NULL, 'message-1', 'On it.', 'otto', 'task-1')",
            "INSERT INTO otto_task_read (taskId, readAt) VALUES ('task-1', 7)",
        )

        /** Version 6 has a message's file and the table of saved files. */
        val VERSION_6_ROWS = listOf(
            "INSERT INTO otto_task (id, title, project, state, summary, waitingOn, workers, workbench, isWork, " +
                "createdAt, updatedAt, hue) VALUES ('task-1', 'Ship the colours', 'otto', 'Running', NULL, NULL, " +
                "'[]', NULL, 0, 1, 2, 2)",
            "INSERT INTO otto_message (id, role, text, taskId, source, createdAt, delivery, actionId, aboutTaskId, " +
                "fileId, fileName, fileMime, fileSize, fileTitle, filePath) VALUES ('message-1', 'Assistant', " +
                "'On it.', 'task-1', NULL, 3, 'Delivered', NULL, 'task-1', 'file-1', 'spec.md', 'text/markdown', 9, " +
                "NULL, NULL)",
            "INSERT INTO otto_file (fileId, path, savedAt) VALUES ('file-1', '/files/spec.md', 8)",
        )
    }
}
