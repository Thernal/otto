package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** What a terminal draws of its own: its ground, its cursor, and what was typed and is not back yet. */
@Immutable
internal data class OtTerminalColors(
    val ground: Color,
    val cursor: Color,
    val typed: Color,
)
