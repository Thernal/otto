package io.thernal.otto.features.otto.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext
import okio.FileSystem
import okio.Path.Companion.toOkioPath

/** `otto-files/<fileId>/<name>` in the directory the desktop's launcher gave the app. */
actual fun ottoFileStorage(platformContext: PlatformContext): OttoFileStorage {
    return OttoFileStorageImpl(
        root = platformContext.filesDirectory.toOkioPath() / FOLDER,
        fileSystem = FileSystem.SYSTEM,
    )
}

private const val FOLDER = "otto-files"
