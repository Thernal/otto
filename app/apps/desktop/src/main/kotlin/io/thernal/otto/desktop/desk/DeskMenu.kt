package io.thernal.otto.desktop.desk

/** The menus of the macOS menu bar, in order; the application's own menu is the system's. */
enum class DeskMenu(val label: String) {
    File("File"),
    Edit("Edit"),
    View("View"),
    Go("Go"),
    Actions("Actions"),
    Window("Window"),
    Help("Help"),
}
