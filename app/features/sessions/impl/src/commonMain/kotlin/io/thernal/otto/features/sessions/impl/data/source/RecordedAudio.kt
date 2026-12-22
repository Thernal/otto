package io.thernal.otto.features.sessions.impl.data.source

/** A finished recording: the file's [bytes], [durationMs] long. */
class RecordedAudio(
    val bytes: ByteArray,
    val durationMs: Long,
)
