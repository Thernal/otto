package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.runtime.Immutable

/**
 * The words of a terminal's lines around the part in sight, but those of its prompt's box. [first] numbers the first of
 * [rows]: a line keeps its number while the terminal goes on and while it is scrolled.
 */
@Immutable
data class OtTerminalSight(
    val first: Int,
    val rows: List<String>,
)
