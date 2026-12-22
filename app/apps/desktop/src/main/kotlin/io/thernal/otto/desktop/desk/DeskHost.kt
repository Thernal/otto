package io.thernal.otto.desktop.desk

/** What only the application can do to its window and itself: hide the window, minimise it, quit. */
class DeskHost(
    val onCloseWindow: () -> Unit = {},
    val onMinimise: () -> Unit = {},
    val onQuit: () -> Unit = {},
)
