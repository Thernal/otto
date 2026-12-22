package io.thernal.otto.desktop

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.MenuScope
import io.thernal.otto.desktop.desk.DeskEntry
import io.thernal.otto.desktop.desk.DeskMenu

/** Off macOS there is no menu bar: the tray holds its menus, each entry with its keys. Quit stays the tray's own. */
@Composable
internal fun MenuScope.TrayEntries(entries: List<DeskEntry>) {
    DeskMenu.entries.forEach { menu ->
        val items = entries.filter { it.menu == menu }
        if (items.isNotEmpty()) {
            Menu(menu.label) {
                items.forEach { entry ->
                    if (entry.isDividedAbove) {
                        Separator()
                    }
                    val keys = entry.chord?.let { "  (${it.label()})" }.orEmpty()
                    Item(text = entry.label + keys, enabled = entry.isEnabled, onClick = entry.run)
                }
            }
        }
    }
}
