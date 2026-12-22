package io.thernal.otto.features.otto.impl.data.source

import androidx.room.Room
import androidx.room.RoomDatabase
import io.thernal.otto.core.platform.api.data.PlatformContext

internal actual fun ottoDatabaseBuilder(platformContext: PlatformContext): RoomDatabase.Builder<OttoDatabase> {
    val context = platformContext.context
    return Room.databaseBuilder<OttoDatabase>(
        context = context,
        name = context.getDatabasePath(OTTO_DATABASE_NAME).absolutePath,
    ).withManualMigrations()
}
