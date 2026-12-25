package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import io.thernal.otto.core.designsystem.foundation.ot.OtColors

/** How an [OtTerminalMark] is drawn: [wash] over the row, [sign] in its first cell. */
@Immutable
internal data class OtTerminalMarkStyle(
    val wash: Color,
    val ink: Color = Color.Unspecified,
    val sign: String? = null,
)

/** How the line [number] is drawn, `null` for one that does not move; `null`: as it is. */
internal fun OtTerminalMarks.styleOf(
    number: Int?,
    colors: OtColors,
): OtTerminalMarkStyle? {
    val mark = number?.let(byLine::get)
    val style = when (mark?.kind) {
        OtTerminalMark.Kind.Open -> null

        OtTerminalMark.Kind.Kept -> OtTerminalMarkStyle(
            wash = colors.interactive01.copy(alpha = KEPT),
            ink = colors.interactive01,
            sign = "❯",
        )

        OtTerminalMark.Kind.Chosen -> OtTerminalMarkStyle(
            wash = colors.interactive01.copy(alpha = CHOSEN),
            ink = colors.interactive01,
            sign = "❯",
        )

        OtTerminalMark.Kind.Sent -> OtTerminalMarkStyle(
            wash = Color.Transparent,
            ink = colors.success,
            sign = "✓",
        )

        null -> if (isChoosing) {
            OtTerminalMarkStyle(wash = colors.background01.copy(alpha = BACK))
        } else {
            null
        }
    }
    return if (mark?.isFirst == false) {
        style?.copy(sign = null)
    } else {
        style
    }
}

private const val KEPT = 0.16f
private const val CHOSEN = 0.3f

/** How far a line that cannot be chosen goes back into the ground. */
private const val BACK = 0.62f
