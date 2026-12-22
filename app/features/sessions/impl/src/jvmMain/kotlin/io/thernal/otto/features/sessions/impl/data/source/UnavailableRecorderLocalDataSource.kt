package io.thernal.otto.features.sessions.impl.data.source

import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.platform.api.data.PlatformContext

actual fun platformRecorderLocalDataSource(platformContext: PlatformContext): RecorderLocalDataSource {
    return UnavailableRecorderLocalDataSource()
}

/** The desktop records nothing yet: the JVM encodes no compressed audio by itself. */
internal class UnavailableRecorderLocalDataSource : RecorderLocalDataSource {
    override val isAvailable: Boolean = false

    override fun start() {
        throw Failure(message = "Recording is not available on the desktop yet")
    }

    override suspend fun stop(): RecordedAudio? {
        return null
    }

    override fun cancel() {
        // Nothing records.
    }
}
