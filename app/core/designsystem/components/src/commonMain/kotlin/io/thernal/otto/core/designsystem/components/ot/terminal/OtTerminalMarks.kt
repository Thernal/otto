package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.runtime.Immutable

/**
 * The marks on a terminal's lines, by the numbers [OtTerminalSight] gives them. [isChoosing]: a tap chooses a line
 * instead of [OtTerminalScreen]'s own, and the lines with no mark go back.
 */
@Immutable
data class OtTerminalMarks(
    val byLine: Map<Int, OtTerminalMark> = emptyMap(),
    val isChoosing: Boolean = false,
) {
    /** The last row of the line that was chosen: it stays in sight as the keyboard comes. */
    internal val chosen: Int? = byLine.filterValues { mark -> mark.kind == OtTerminalMark.Kind.Chosen }.keys.maxOrNull()
}
