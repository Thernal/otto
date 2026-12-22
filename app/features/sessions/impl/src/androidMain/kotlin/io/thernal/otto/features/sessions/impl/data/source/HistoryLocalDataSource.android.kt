package io.thernal.otto.features.sessions.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext
import kotlinx.coroutines.Dispatchers
import okio.FileSystem
import okio.Path.Companion.toOkioPath

/** `filesDir/history/{macId}/{sessionId}.json`. */
@Suppress("InjectDispatcher") // The files' own dispatcher, chosen once here for the platform.
actual fun historyLocalDataSource(platformContext: PlatformContext): HistoryLocalDataSource {
    return HistoryLocalDataSourceImpl(
        root = platformContext.context.filesDir.resolve(FOLDER).toOkioPath(),
        fileSystem = FileSystem.SYSTEM,
        dispatcher = Dispatchers.IO,
    )
}

private const val FOLDER = "history"
