package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.runtime.Immutable

/**
 * What was typed at the cursor and is not in the frame yet: [back] characters before it taken back, then [text]
 * written.
 */
@Immutable
data class OtTerminalTyped(
    val text: String = "",
    val back: Int = 0,
) {
    val isEmpty: Boolean get() = text.isEmpty() && back == 0
}
