package io.thernal.otto.features.sessions.impl.domain.model

/** A message as the Mac said it: a sound file's [bytes], [durationMs] long. */
class SpokenMessage(
    val bytes: ByteArray,
    val durationMs: Long,
)
