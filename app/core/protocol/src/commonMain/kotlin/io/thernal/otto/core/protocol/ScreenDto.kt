package io.thernal.otto.core.protocol

import kotlinx.serialization.Serializable

/**
 * `/screens/{macId}/{sessionId}`: the pane's text with its colours (SGR sequences), only while someone watches. [back]:
 * how many lines further up than the pane itself.
 */
@Serializable
data class ScreenDto(
    val text: String,
    val cols: Int,
    val rows: Int,
    val cursor: ScreenCursorDto? = null,
    val back: Int? = null,
    val at: Long,
)
