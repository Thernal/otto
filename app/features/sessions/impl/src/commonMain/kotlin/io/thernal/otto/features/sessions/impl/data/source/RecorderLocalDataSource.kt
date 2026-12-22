package io.thernal.otto.features.sessions.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext

/** The microphone into a file: AAC in MPEG-4 (`audio/mp4`), 16 kHz mono — what whisper.cpp takes on the Mac. */
interface RecorderLocalDataSource {
    val isAvailable: Boolean

    /** Starts a recording, dropping one left running; throws a `Failure` when the microphone cannot be had. */
    fun start()

    /** Stops the recording: what it holds, `null` when nothing was recorded. */
    suspend fun stop(): RecordedAudio?

    /** Stops and drops the recording, if one runs. */
    fun cancel()
}

expect fun platformRecorderLocalDataSource(platformContext: PlatformContext): RecorderLocalDataSource
