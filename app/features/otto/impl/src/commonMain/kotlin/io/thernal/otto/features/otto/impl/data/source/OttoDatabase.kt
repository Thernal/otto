package io.thernal.otto.features.otto.impl.data.source

import androidx.room.AutoMigration
import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import io.thernal.otto.features.otto.impl.data.model.OttoActionEntity
import io.thernal.otto.features.otto.impl.data.model.OttoFileEntity
import io.thernal.otto.features.otto.impl.data.model.OttoMessageEntity
import io.thernal.otto.features.otto.impl.data.model.OttoTaskEntity
import io.thernal.otto.features.otto.impl.data.model.OttoTaskReadEntity

/** The phone's copy of the chat with Otto, of its tasks, its action cards and the files it handed the owner; the Realtime Database only carries them. */
@Database(
    entities = [
        OttoMessageEntity::class,
        OttoTaskEntity::class,
        OttoTaskReadEntity::class,
        OttoActionEntity::class,
        OttoFileEntity::class,
    ],
    version = 10,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 8, to = 9),
        AutoMigration(from = 9, to = 10),
    ],
)
@ConstructedBy(OttoDatabaseConstructor::class)
abstract class OttoDatabase : RoomDatabase() {
    abstract fun ottoDao(): OttoDao
}

// Room's compiler writes the `actual` for every target.
@Suppress("KotlinNoActualForExpect")
expect object OttoDatabaseConstructor : RoomDatabaseConstructor<OttoDatabase> {
    override fun initialize(): OttoDatabase
}
