package io.thernal.otto.features.sessions.impl.data.model

import kotlinx.serialization.Serializable

/** The `tts` command's output: the message as the Mac said it, [data] the file as base64, [mime] `audio/mp4`. */
@Serializable
data class SpokenMessageDto(
    val mime: String,
    val durationMs: Long,
    val data: String,
)
