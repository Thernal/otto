package io.thernal.otto.features.otto.impl.data.source

import androidx.room.Room
import androidx.room.RoomDatabase
import io.thernal.otto.core.platform.api.data.PlatformContext
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

@OptIn(ExperimentalForeignApi::class)
internal actual fun ottoDatabaseBuilder(platformContext: PlatformContext): RoomDatabase.Builder<OttoDatabase> {
    val documents = NSFileManager.defaultManager.URLForDirectory(
        directory = NSDocumentDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )
    return Room.databaseBuilder<OttoDatabase>(name = requireNotNull(documents?.path) + "/" + OTTO_DATABASE_NAME)
        .withManualMigrations()
}
