package io.thernal.otto.desktop.layout

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The limits of the panes, and the arithmetic of fitting them into a window. */
object DeskPanes {
    val Rail: Dp = 72.dp
    val ChatStrip: Dp = 48.dp
    val SidebarMin: Dp = 200.dp
    val SidebarMax: Dp = 400.dp
    val RailSnap: Dp = 120.dp
    val ChatMin: Dp = 320.dp
    val ChatMax: Dp = 560.dp
    val MainMin: Dp = 520.dp

    /** A drag of the sidebar's border to [raw] wide: under the snap it is the rail, else clamped to the limits and [ceiling]. */
    fun sidebarDrag(raw: Dp, ceiling: Dp = SidebarMax): SidebarChoice {
        if (raw < RailSnap) {
            return SidebarChoice(isRail = true, width = Rail)
        }
        return SidebarChoice(isRail = false, width = raw.coerceIn(SidebarMin, maxOf(SidebarMin, minOf(SidebarMax, ceiling))))
    }

    /** A drag of the Otto column's border to [raw] wide, clamped to the limits and [ceiling]. */
    fun chatDrag(raw: Dp, ceiling: Dp = ChatMax): Dp {
        return raw.coerceIn(ChatMin, maxOf(ChatMin, minOf(ChatMax, ceiling)))
    }

    /**
     * The panes in a window [window] wide, from the remembered [sidebar] and [chat] widths: the main column keeps
     * [MainMin]. When it would not, the Otto column narrows to its minimum, then the sidebar to its own; then the Otto
     * column is drawn as its strip (the sidebar taking back what it gave) and last the sidebar as the rail. The
     * remembered choices stay as they are.
     */
    fun fit(window: Dp, sidebar: Dp, isRail: Boolean, chat: Dp, isChatCollapsed: Boolean): PanesFit {
        val sidebarWanted = if (isRail) Rail else sidebar
        var chatWidth = if (isChatCollapsed) {
            ChatStrip
        } else {
            narrowed(wanted = chat, floor = ChatMin, room = window - MainMin - sidebarWanted)
        }
        fun sidebarFor(chatWidth: Dp): Dp {
            return if (isRail) Rail else narrowed(wanted = sidebar, floor = SidebarMin, room = window - MainMin - chatWidth)
        }
        var sidebarWidth = sidebarFor(chatWidth)
        val isChatStrip = isChatCollapsed || window - sidebarWidth - chatWidth < MainMin
        if (isChatStrip) {
            chatWidth = ChatStrip
            sidebarWidth = sidebarFor(chatWidth)
        }
        val showsRail = isRail || window - sidebarWidth - chatWidth < MainMin
        if (showsRail) {
            sidebarWidth = Rail
        }
        return PanesFit(sidebarWidth = sidebarWidth, isRail = showsRail, chatWidth = chatWidth, isChatStrip = isChatStrip)
    }

    /** [wanted] when the [room] holds it, else as narrow as the room, but never under [floor]. */
    private fun narrowed(wanted: Dp, floor: Dp, room: Dp): Dp {
        return minOf(wanted, maxOf(floor, room))
    }
}
