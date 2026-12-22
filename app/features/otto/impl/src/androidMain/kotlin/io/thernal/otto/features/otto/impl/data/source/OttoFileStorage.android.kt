package io.thernal.otto.features.otto.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext
import okio.FileSystem
import okio.Path.Companion.toOkioPath

/** `filesDir/otto-files/<fileId>/<name>`: the folder the app's FileProvider shares. */
actual fun ottoFileStorage(platformContext: PlatformContext): OttoFileStorage {
    return OttoFileStorageImpl(
        root = platformContext.context.filesDir.resolve(FOLDER).toOkioPath(),
        fileSystem = FileSystem.SYSTEM,
    )
}

private const val FOLDER = "otto-files"
