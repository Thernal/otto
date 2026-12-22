package io.thernal.otto.features.sessions.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import okio.FileSystem
import okio.Path.Companion.toPath
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

/** `Application Support/history/{macId}/{sessionId}.json`: the app's own, never shown in Files. */
@OptIn(ExperimentalForeignApi::class)
@Suppress("InjectDispatcher") // The files' own dispatcher, chosen once here for the platform.
actual fun historyLocalDataSource(platformContext: PlatformContext): HistoryLocalDataSource {
    val support = NSFileManager.defaultManager.URLForDirectory(
        directory = NSApplicationSupportDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )
    return HistoryLocalDataSourceImpl(
        root = (requireNotNull(support?.path) + "/" + FOLDER).toPath(),
        fileSystem = FileSystem.SYSTEM,
        dispatcher = Dispatchers.IO,
    )
}

private const val FOLDER = "history"
