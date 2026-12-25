package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.runtime.Immutable

/** What stands on a terminal's row beside its own text; its sign is drawn when the row [isFirst] of what it marks. */
@Immutable
data class OtTerminalMark(
    val kind: Kind,
    val isFirst: Boolean = true,
) {
    enum class Kind {
        /** It can be chosen: it stays as bright as it is while the others go back. */
        Open,
        Kept,
        Chosen,
        Sent,
    }
}
