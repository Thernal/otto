package io.thernal.otto.features.otto.impl.data.source

import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * Version 8: a task's `isWork` becomes its `profile` (`work` or `personal`), and a message may name the profile whose
 * main chat it is in. The task table is made again — a column cannot be dropped with a default and a `NOT NULL` kept
 * — from the CREATE statement in `8.json`, every other column and row kept.
 */
private val Migration7To8 = object : Migration(startVersion = 7, endVersion = 8) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `otto_task_8` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `project` TEXT, " +
                "`state` TEXT NOT NULL, `summary` TEXT, `waitingOn` TEXT, `workers` TEXT NOT NULL, `workbench` TEXT, " +
                "`profile` TEXT NOT NULL DEFAULT 'personal', `createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, `hue` INTEGER NOT NULL DEFAULT -1, PRIMARY KEY(`id`))",
        )
        connection.execSQL(
            "INSERT INTO `otto_task_8` (`id`, `title`, `project`, `state`, `summary`, `waitingOn`, `workers`, " +
                "`workbench`, `profile`, `createdAt`, `updatedAt`, `hue`) SELECT `id`, `title`, `project`, `state`, " +
                "`summary`, `waitingOn`, `workers`, `workbench`, " +
                "CASE WHEN `isWork` != 0 THEN 'work' ELSE 'personal' END, `createdAt`, `updatedAt`, `hue` " +
                "FROM `otto_task`",
        )
        connection.execSQL("DROP TABLE `otto_task`")
        connection.execSQL("ALTER TABLE `otto_task_8` RENAME TO `otto_task`")
        connection.execSQL("ALTER TABLE `otto_message` ADD COLUMN `profile` TEXT")
    }
}

/** The migrations written by hand — the others are Room's automatic ones; both platforms' builders add these. */
internal val OttoManualMigrations: List<Migration> = listOf(Migration7To8)

/** The builder with [OttoManualMigrations] registered. */
internal fun RoomDatabase.Builder<OttoDatabase>.withManualMigrations(): RoomDatabase.Builder<OttoDatabase> {
    OttoManualMigrations.forEach { migration -> addMigrations(migration) }
    return this
}
