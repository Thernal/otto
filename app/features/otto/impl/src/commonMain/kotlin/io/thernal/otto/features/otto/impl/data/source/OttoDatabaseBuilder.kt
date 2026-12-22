package io.thernal.otto.features.otto.impl.data.source

import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.thernal.otto.core.platform.api.data.PlatformContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * Opens the database — in the file where the platform keeps an app's data, the same SQLite, bundled, on both —
 * and hands out its one DAO, so Room stays inside this module. Open it once for the app's run.
 */
fun ottoDao(
    platformContext: PlatformContext,
    queryDispatcher: CoroutineDispatcher = Dispatchers.IO,
): OttoDao {
    return ottoDatabaseBuilder(platformContext = platformContext)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(queryDispatcher)
        .build()
        .ottoDao()
}

internal expect fun ottoDatabaseBuilder(platformContext: PlatformContext): RoomDatabase.Builder<OttoDatabase>

internal const val OTTO_DATABASE_NAME = "otto.db"
