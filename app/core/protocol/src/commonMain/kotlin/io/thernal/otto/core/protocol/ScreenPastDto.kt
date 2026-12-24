package io.thernal.otto.core.protocol

import kotlinx.serialization.Serializable

/** `screenPast`: the last lines a watched session's program wrote, its screen among them, [cols] wide. */
@Serializable
data class ScreenPastDto(
    val text: String,
    val cols: Int,
)
