package io.thernal.otto.desktop.layout

import java.awt.Rectangle

/** The window's frame in screen points; [isMaximised] is the state, [x], [y], [width] and [height] the floating frame. */
data class WindowFrame(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val isMaximised: Boolean = false,
) {
    /** Whether the frame lies inside one of the connected [screens]: otherwise it is not brought back. */
    fun fits(screens: List<Rectangle>): Boolean {
        return width > 0 && height > 0 && screens.any { it.contains(Rectangle(x, y, width, height)) }
    }
}
