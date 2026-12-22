package io.thernal.otto.features.sessions.impl.data.source

import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.platform.api.data.PlatformContext

actual fun platformPlayerLocalDataSource(platformContext: PlatformContext): PlayerLocalDataSource {
    return UnavailablePlayerLocalDataSource()
}

/** The desktop plays nothing yet: the JVM decodes no compressed audio by itself. */
internal class UnavailablePlayerLocalDataSource : PlayerLocalDataSource {
    override val isAvailable: Boolean = false

    override suspend fun play(bytes: ByteArray) {
        throw Failure(message = "Playing is not available on the desktop yet")
    }
}
