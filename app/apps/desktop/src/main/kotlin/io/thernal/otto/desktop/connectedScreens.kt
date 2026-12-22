package io.thernal.otto.desktop

import java.awt.GraphicsEnvironment
import java.awt.Rectangle

/** The bounds of every screen connected now, in the points the window's frame is told in. */
internal fun connectedScreens(): List<Rectangle> {
    if (GraphicsEnvironment.isHeadless()) {
        return emptyList()
    }
    return GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds }
}
