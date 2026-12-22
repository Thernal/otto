package io.thernal.otto.features.sessions.impl.domain.repository

/**
 * A long message spoken for the Mac to write down: the phone records it, whisper.cpp on the Mac writes it down — the
 * phone's own recognizer stops at a pause and misses the projects' names.
 */
interface RecordingRepository {
    /** Whether the phone can record at all. */
    val isAvailable: Boolean

    /** Starts recording from the microphone, dropping a recording left running. Throws when it cannot. */
    fun start()

    /**
     * Stops recording and has the Mac [macId] write it down, [sessionId]'s project first among the words it listens
     * for: the text. Throws when nothing was recorded, it was not sent, or the Mac did not write it down.
     */
    suspend fun transcribe(
        macId: String,
        sessionId: String,
    ): String

    /** Stops and drops the recording. */
    fun cancel()
}
