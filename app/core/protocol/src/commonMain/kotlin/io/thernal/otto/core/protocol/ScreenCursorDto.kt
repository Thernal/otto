package io.thernal.otto.core.protocol

import kotlinx.serialization.Serializable

/** The cursor's column and row on a screen, from its top left. */
@Serializable
data class ScreenCursorDto(
    val x: Int,
    val y: Int,
)
