package io.thernal.otto.desktop.layout

import androidx.compose.ui.unit.Dp

/** The widths the panes are drawn at in a window: what the remembered choices come to once the main column has its share. */
data class PanesFit(
    val sidebarWidth: Dp,
    val isRail: Boolean,
    val chatWidth: Dp,
    val isChatStrip: Boolean,
)
