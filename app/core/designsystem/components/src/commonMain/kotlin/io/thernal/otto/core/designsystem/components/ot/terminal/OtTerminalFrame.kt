package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.runtime.Immutable

/**
 * What a terminal shows at one moment: its lines with their colours (ANSI's SGR sequences), its size in cells, and where
 * its cursor is. [back]: how many lines further up than its end.
 */
@Immutable
data class OtTerminalFrame(
    val text: String,
    val cols: Int,
    val rows: Int,
    val cursor: Cursor? = null,
    val back: Int = 0,
) {
    data class Cursor(
        val x: Int,
        val y: Int,
    )
}
