package io.thernal.otto.features.otto.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext
import kotlinx.cinterop.ExperimentalForeignApi
import okio.FileSystem
import okio.Path.Companion.toPath
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

@OptIn(ExperimentalForeignApi::class)
actual fun ottoFileStorage(platformContext: PlatformContext): OttoFileStorage {
    val documents = NSFileManager.defaultManager.URLForDirectory(
        directory = NSDocumentDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )
    return OttoFileStorageImpl(
        root = (requireNotNull(documents?.path) + "/otto-files").toPath(),
        fileSystem = FileSystem.SYSTEM,
    )
}
