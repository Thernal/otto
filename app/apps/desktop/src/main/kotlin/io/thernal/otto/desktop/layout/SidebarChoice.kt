package io.thernal.otto.desktop.layout

import androidx.compose.ui.unit.Dp

/** What a drag of the sidebar's border comes to: the rail, or a [width] inside the limits. */
data class SidebarChoice(val isRail: Boolean, val width: Dp)
