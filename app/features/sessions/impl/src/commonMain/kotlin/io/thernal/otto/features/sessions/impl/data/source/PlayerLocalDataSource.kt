package io.thernal.otto.features.sessions.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext

/** The phone's speaker, or its headphones: a sound file as the Mac sends it, AAC in MPEG-4 (`audio/mp4`). */
interface PlayerLocalDataSource {
    val isAvailable: Boolean

    /** Plays [bytes] to their end; cancelled, it stops. Throws a `Failure` when they cannot be played. */
    suspend fun play(bytes: ByteArray)
}

expect fun platformPlayerLocalDataSource(platformContext: PlatformContext): PlayerLocalDataSource
