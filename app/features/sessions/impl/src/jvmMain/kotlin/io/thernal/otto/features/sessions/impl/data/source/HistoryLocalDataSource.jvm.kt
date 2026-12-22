package io.thernal.otto.features.sessions.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext
import kotlinx.coroutines.Dispatchers
import okio.FileSystem
import okio.Path.Companion.toOkioPath

/** `history/{macId}/{sessionId}.json` in the directory the desktop's launcher gave the app. */
@Suppress("InjectDispatcher") // The files' own dispatcher, chosen once here for the platform.
actual fun historyLocalDataSource(platformContext: PlatformContext): HistoryLocalDataSource {
    return HistoryLocalDataSourceImpl(
        root = platformContext.filesDirectory.toOkioPath() / FOLDER,
        fileSystem = FileSystem.SYSTEM,
        dispatcher = Dispatchers.IO,
    )
}

private const val FOLDER = "history"
