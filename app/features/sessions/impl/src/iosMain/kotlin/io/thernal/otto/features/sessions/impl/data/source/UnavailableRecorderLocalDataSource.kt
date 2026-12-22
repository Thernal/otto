package io.thernal.otto.features.sessions.impl.data.source

import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.platform.api.data.PlatformContext

actual fun platformRecorderLocalDataSource(platformContext: PlatformContext): RecorderLocalDataSource {
    return UnavailableRecorderLocalDataSource()
}

/** iOS records nothing yet: `AVAudioRecorder` comes with the rest of iOS. */
internal class UnavailableRecorderLocalDataSource : RecorderLocalDataSource {
    override val isAvailable: Boolean = false

    override fun start() {
        throw Failure(message = "Recording is not available on iOS yet")
    }

    override suspend fun stop(): RecordedAudio? {
        return null
    }

    override fun cancel() {
        // Nothing records.
    }
}
