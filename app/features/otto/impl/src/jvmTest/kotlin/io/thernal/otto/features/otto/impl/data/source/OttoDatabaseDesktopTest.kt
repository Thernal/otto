package io.thernal.otto.features.otto.impl.data.source

import kotlinx.coroutines.flow.first
import androidx.room.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import io.thernal.otto.core.platform.api.data.PlatformContext
import io.thernal.otto.features.otto.impl.data.model.OttoFileEntity
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The desktop's database on the real SQLite: kept in the launcher's directory, and opened from every version whose
 * schema is committed. Room checks the migrated tables against the entities as it opens them.
 */
class OttoDatabaseDesktopTest {
    private val folder: Path = Files.createTempDirectory("otto-database")

    @AfterTest
    fun deleteFolder() {
        folder.toFile().deleteRecursively()
    }

    @Test
    fun `the database is kept in the launcher's directory`() = runTest {
        val dao = ottoDao(platformContext = PlatformContext(filesDirectory = folder))

        dao.upsertFile(OttoFileEntity(fileId = "file-1", path = "/files/spec.md", savedAt = 8))

        assertEquals(expected = "/files/spec.md", actual = dao.file(fileId = "file-1")?.path)
        assertTrue(folder.resolve(OTTO_DATABASE_NAME).exists())
    }

    @Test
    fun `a database of every kept version opens at the latest one`() = runTest {
        val schemas = schemas()
        val latest = schemas.keys.max()
        for ((version, schema) in schemas) {
            val path = folder.resolve("version-$version.db").toString()
            create(path = path, version = version, schema = schema)

            val database = Room.databaseBuilder<OttoDatabase>(name = path)
                .withManualMigrations()
                .setDriver(BundledSQLiteDriver())
                .build()
            assertEquals(
                expected = emptyList(),
                actual = database.ottoDao().observeFiles().first(),
                message = "from $version",
            )
            database.close()

            assertEquals(expected = latest, actual = userVersion(path = path), message = "from $version")
        }
    }

    private fun create(
        path: String,
        version: Int,
        schema: JsonObject,
    ) {
        BundledSQLiteDriver().open(path).use { connection ->
            schema.getValue("entities").jsonArray.map { entity -> entity.jsonObject }.forEach { entity ->
                val table = entity.getValue("tableName").jsonPrimitive.content
                connection.create(from = entity, table = table)
                entity["indices"]?.jsonArray?.forEach { index ->
                    connection.create(
                        from = index.jsonObject,
                        table = table,
                    )
                }
            }
            schema.getValue(
                "setupQueries",
            ).jsonArray.forEach { query -> connection.execSQL(query.jsonPrimitive.content) }
            connection.execSQL("PRAGMA user_version = $version")
        }
    }

    private fun SQLiteConnection.create(
        from: JsonObject,
        table: String,
    ) {
        execSQL(from.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
    }

    private fun userVersion(path: String): Int {
        return BundledSQLiteDriver().open(path).use { connection ->
            connection.prepare("PRAGMA user_version").use { statement ->
                statement.step()
                statement.getLong(0).toInt()
            }
        }
    }

    /** The committed schemas by version, oldest first. */
    private fun schemas(): Map<Int, JsonObject> {
        val root = File(System.getProperty("otto.schemas") ?: fail("otto.schemas is not set"))
        return root.resolve(checkNotNull(OttoDatabase::class.qualifiedName))
            .listFiles()
            .orEmpty()
            .associate { file ->
                val json = Json.parseToJsonElement(file.readText()).jsonObject
                file.nameWithoutExtension.toInt() to json.getValue("database").jsonObject
            }
            .toSortedMap()
            .also { found -> assertTrue(found.isNotEmpty(), "no schemas in $root") }
    }
}
