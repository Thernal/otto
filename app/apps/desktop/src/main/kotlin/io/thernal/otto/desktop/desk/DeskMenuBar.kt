package io.thernal.otto.desktop.desk

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBar

/**
 * The menu bar of macOS, the screen's own, drawn from the [entries]; elsewhere the tray holds them ([deskShortcut] the
 * keys). A menu holds its entries in the registry's order;
 * an entry that is off is dimmed, not left out; an accelerator the system's application menu binds (Settings, Quit)
 * is not registered a second time.
 */
@Composable
internal fun FrameWindowScope.DeskMenuBar(entries: List<DeskEntry>) {
    MenuBar {
        DeskMenu.entries.forEach { menu ->
            val items = entries.filter { it.menu == menu }
            if (items.isNotEmpty()) {
                Menu(menu.label) {
                    items.forEach { entry ->
                        if (entry.isDividedAbove) {
                            Separator()
                        }
                        Item(
                            text = entry.label,
                            onClick = entry.run,
                            enabled = entry.isEnabled,
                            shortcut = entry.chord?.shortcut().takeUnless { entry.isSystemKey },
                        )
                    }
                }
            }
        }
    }
}
